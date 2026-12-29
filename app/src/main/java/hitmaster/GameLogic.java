package hitmaster;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

import hitmaster.design.Card;
import hitmaster.design.PlayerCard;
import hitmaster.design.SongCard;
import hitmaster.design.WinnerPane;
import hitmaster.models.GameMode;
import hitmaster.models.GameOptions;
import hitmaster.models.Player;
import hitmaster.models.Song;
import hitmaster.models.SongDTO;
import hitmaster.services.CardColor;
import hitmaster.services.Database;
import hitmaster.services.Log;
import hitmaster.services.MusicPlayer;
import hitmaster.services.NetworkManager;
import hitmaster.services.SessionManager;
import hitmaster.views.GameView;
import hitmaster.views.StealView;
import javafx.application.Platform;
import javafx.stage.Stage;

public final class GameLogic {

    private final GameView VIEW;
    private final MusicPlayer MUSICPLAYER;
    private final boolean MULTIPLAYER;
    private int currentPlayerIdx = 0;
    private boolean hasPlayer = false;

    // Players
    private final Player[] PLAYERS;
    private Player OWN_PLAYER;
    private List<Song> currentSongsInStrip = new ArrayList<>();

    // Game Options
    private final GameOptions OPTIONS;

    private final List<Song> SONGS;
    private Song currentSong;
    private int remaining_cards;

    // LAN connection
    private NetworkManager networkManager;
    private boolean isHost;

    private final AtomicBoolean clientReady = new AtomicBoolean(false);
    private final AtomicBoolean hostReady = new AtomicBoolean(false);

    // Ping objects
    private final ScheduledExecutorService pingScheduler = Executors.newSingleThreadScheduledExecutor();

    private static final long PING_INTERVAL_MS = 2000;
    private static final long PING_TIMEOUT_MS = 5000;

    private long pingId = 0;
    private long pendingPingId = -1;
    private long pingSentAt;

    private int currentPing = -1;

    // Regex Patterns
    private static final Pattern DIACRITICS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Pattern SPECIAL_CHARS = Pattern.compile("[^a-z0-9 ]");

    /**
     * Constructor for GameLogic class.
     * Creates a new GameView and waits for LAN connection if LAN game is enabled.
     * Host player / player 1 starts with the game.
     * @param options GameOptions containing move time, steal time and players.
     * @param isHost Boolean if player with this GameLogic instance is hosting/owning the game.
     * @param netManager LAN connection (if null, game runs offline).
     */
    public GameLogic(GameOptions options, boolean isHost, NetworkManager netManager) {
        this.MUSICPLAYER = new MusicPlayer();
        hasPlayer = MUSICPLAYER.validateConnection();

        this.OPTIONS = options;
        this.PLAYERS = OPTIONS.players;
        this.MULTIPLAYER = (PLAYERS.length > 1);

        this.isHost = isHost;
        this.networkManager = netManager;

        for (Player player : PLAYERS) {
            player.hitmasterPoints = OPTIONS.startChips;
        }

        // 1) Show GameView
        // ----- HOST & SINGLEPLAYER LOGIC -----
        if (isHost) {
            this.VIEW = new GameView(this);
            if (MULTIPLAYER)
                VIEW.initializeOpponentPane(PLAYERS[1]);
        }

        // ----- CLIENT LOGIC -----
        else {
            this.VIEW = new GameView(this);
            VIEW.initializeOpponentPane(PLAYERS[0]);
        }


        // 2) Wait for LAN connection
        if (networkManager != null) {
            this.initializeNetworkListener();

            // ----- HOST LOGIC -----
            if (isHost) {
                Log.Info("Waiting for Client...");
                while (!clientReady.get() && netManager != null) {
                    // Wait...
                }
                this.sendObject("HOST_READY");
            }

            // ----- CLIENT LOGIC -----
            else {
                Log.Info("Waiting for Host...");
                do {
                    this.sendObject("CLIENT_READY");
                    try {
                        Thread.sleep(1000);
                    }
                    catch (InterruptedException e) {
                        //
                    }
                } while (!hostReady.get());
            }
        }

        // 3) Initialize Database
        // ----- HOST & SINGLEPLAYER LOGIC -----
        if (isHost) {
            SONGS = loadSongs(1000);

            remaining_cards = SONGS.size();
            this.sendObject("UPDATE_STACK:" + remaining_cards);
        }

        // ----- CLIENT LOGIC -----
        else {
            SONGS = new ArrayList<>();
        }

        // 4) Initialize Starting Cards for all players
        if (MULTIPLAYER) {
            if (isHost) {
                // ----- HOST LOGIC -----
                Song clientStartSong = SONGS.removeFirst();
                int clientStartColorIdx = CardColor.getRandom().getIdx();
                PLAYERS[1].songs.add(clientStartSong);
                VIEW.addOpponentCard(clientStartSong, clientStartColorIdx);
                remaining_cards--;

                Song hostStartSong = SONGS.removeFirst();
                PLAYERS[0].songs.add(hostStartSong);
                int hostStartColorIdx = VIEW.addToCardStrip(hostStartSong).getIdx();
                remaining_cards--;

                // Send Starting Cards to Client
                if (networkManager != null) {
                    this.sendObject(new SongDTO(clientStartSong, clientStartColorIdx, "CLIENT_STRIP"));
                    this.sendObject(new SongDTO(hostStartSong, hostStartColorIdx, "OPPONENT_PANE"));
                }
            } 
        }
        else {
            // ----- SINGLEPLAYER LOGIC -----
            Song startSong = SONGS.removeFirst();
            PLAYERS[0].songs.add(startSong);
            VIEW.addToCardStrip(startSong);
            remaining_cards--;
        }

        // 5) Add first song to Card Stack (Host begins)
        if (isHost) addSongToView();

        VIEW.setCurrentPlayer(getCurrentPlayer());

        // 6) Start ping task
        if (isHost) {
            VIEW.setPing(0);
        }
        else {
            startPingSystem();
        }
    }

    // ==============================
    // #region Player Operations
    // ==============================

    /**
     * Gets player object of this instance's user and returns it.
     * UUID of SessionManager is used for the case two players share the same username.
     * 
     * @return Player object of instance's user.
     */
    public Player getLocalPlayer() {
        if (OWN_PLAYER != null) return OWN_PLAYER;

        String sessionId = SessionManager.getInstance().getSessionId();

        for (Player player : PLAYERS) {
            if (player.uuid.equals(sessionId)) {
                OWN_PLAYER = player;
                return OWN_PLAYER;
            }
        }

        return null;
    }

    /**
     * Gets player of current turn and returns it.
     * Uses currentPlayerIdx to get current player.
     * 
     * @return Current player.
     */
    public Player getCurrentPlayer() {
        return PLAYERS[currentPlayerIdx];
    }

    /**
     * Gets the player that had their turn before the current player and returns it.
     * 
     * @return Previous player.
     */
    public Player getPreviousPlayer() {
        if (currentPlayerIdx > 0)
            return PLAYERS[currentPlayerIdx - 1];

        return PLAYERS[PLAYERS.length - 1];
    }

    /**
     * Changes currentPlayerIdx to next player in array.
     * If index reached end of array, it restarts from index 0.
     */
    public void switchToNextPlayer() {
        // 1) Change currentPlayerIdx
        if (currentPlayerIdx == PLAYERS.length - 1) {
            currentPlayerIdx = 0;
        } else {
            currentPlayerIdx++;
        }

        // 2) Update UI
        if (MULTIPLAYER && networkManager == null)
            VIEW.switchSideWithOpponent();

        VIEW.setCurrentPlayer(getCurrentPlayer());
    }

    // #endregion

    // ==============================
    // #region Song Operations
    // ==============================

    /**
     * Loads songs from active sets in database
     * and reduces the amount to {@code limit}.
     * @param limit Maximum limit of songs.
     * @return List of songs, shuffled and reduced to {@code limit}.
     */
    private List<Song> loadSongs(int limit) {
        // Load songs from database
        List<Song> songs = Database.getInstance().getSongFromActiveSets();

        // Shuffle songs and reduce length to 'limit'
        Collections.shuffle(songs);
        if (songs.size() > limit) {
            songs.subList(limit, songs.size()).clear();
        } 

        return songs;
    }

    /**
     * Gets the current song and returns it.
     * @return Current song as Song Object.
     */
    public Song getCurrentSong() {
        return currentSong;
    }

    /**
     * Adds first song from global list SONGS to GameView of the current player.
     * Updates count of remaining cards on GameView.
     * If SONGS list is empty, calculates winner and shows winner pane.
     * Skipped if method is called by client.
     */
    public void addSongToView() {
        if (!isHost) return;

        // If no cards left -> end game
        if (SONGS.size() < 1) {
            Player winner = PLAYERS[0];

            for (Player player : PLAYERS) {
                if (player.songs.size() > winner.songs.size()) {
                    winner = player;
                }
                else if (player.songs.size() == winner.songs.size()) {
                    winner = new Player();
                    winner.uuid = "";
                }
            }

            sendObject("WINNER:" + winner.uuid);
            VIEW.showWinnerPane(winner);

            stopAllTasks();
            return;
        }

        currentSong = SONGS.removeFirst();

        sendObject(new SongDTO(currentSong, "CURRENT"));

        remaining_cards--;
        VIEW.setRemainingCards(remaining_cards);

        if (PLAYERS[currentPlayerIdx].role.equals(Player.Role.CLIENT)) {
            sendObject(new SongDTO(currentSong, "CARD"));
            VIEW.setTimerForOpponent(OPTIONS.turnTime);
            return;
        }

        VIEW.addToCardStack(currentSong);
        sendObject("TIMER");
    }

    /**
     * Inserts the current song into list of songs of {@code player}.
     * Insertion index gets automatically calculated.
     * Prints warning in console if insertion index couldn't get calculated.
     * @param player Player to add current song to.
     */
    public void addSongToPlayer(Player player) {
        // No songs in list
        if (player.songs.isEmpty()) {
            player.songs.addFirst(currentSong);
            return;
        }

        // At start of list
        if (currentSong.year <= player.songs.getFirst().year) {
            player.songs.addFirst(currentSong);
            return;
        }

        // At end of list
        if (currentSong.year >= player.songs.getLast().year) {
            player.songs.addLast(currentSong);
            return;
        }

        // Somewehre in between
        int insertionIdx = -1;
        for (int i = 1; i < player.songs.size(); i++) {
            if (player.songs.get(i - 1).year <= currentSong.year && player.songs.get(i).year >= currentSong.year) {
                insertionIdx = i;
                break;
            }
        }

        if (insertionIdx >= 0) {
            player.songs.add(insertionIdx, currentSong);
        }
        else {
            Log.Warning("Song \"" + currentSong.titles.getFirst() + "\" couldn't get inserted into songs of \"" + player.username + "\": No insertion index found.");
        }
    }

    // #endregion

    // ==============================
    // #region Chip Actions
    // ==============================

    /**
     * Gets the chip count of the currently active player.
     * @return Amount of chips of currently active player.
     */
    public int getChipCountOfCurrentPlayer() {
        return PLAYERS[currentPlayerIdx].hitmasterPoints;
    }

    /**
     * Inserts a SongCard on GameView into the CardStripPane of current player correctly sorted.
     * Removes all Hitmaster Chips from current player.
     */
    public void claimSong() {
        if (getChipCountOfCurrentPlayer() < 3) return;

        getCurrentPlayer().hitmasterPoints = getChipCountOfCurrentPlayer() - 3;

        sendObject("OPPONENT:CHIPS:REMOVE:" + 3);

        VIEW.removeAllHitmasterChips();
        VIEW.insertCardIntoStrip(false);
    }

    /**
     * Skip song fur current player and place new card on their GameView.
     * Removes a Hitmaster chip from current player, if {@code removeChip == true}.
     */
    public void skipSong(boolean removeChip) {
        if (removeChip && PLAYERS[currentPlayerIdx].hitmasterPoints < 1) return;

        sendObject("OPPONENT:" + (removeChip ? "SKIP" : "BYPASS"));
        VIEW.addInfoMessage(this.getCurrentPlayer().username + " skipped the song!");

        if (removeChip) {
            PLAYERS[currentPlayerIdx].hitmasterPoints--;
            VIEW.removeHitmasterChip();
        }

        VIEW.skipCard();
        addSongToView();
    }

    // #endregion

    // ==============================
    // #region Checks & Comparators
    // ==============================

    /**
     * Checks user's inputs and assigns songs and chips to them, according to the game options.
     * @param songList List of songs of user's cards.
     * @param artistInput Artist user entered.
     * @param titleInput Title user entered.
     * @return true if user can keep card; false if not.
     */
    public boolean confirmInput(List<Song> songList, List<Integer> colorIdxs, String artistInput, String titleInput, int yearInput) {
        // Check artist input
        boolean artistCorrect = checkArtistInformation(artistInput);
        if (artistCorrect) {
            VIEW.setArtistInputCorrect(true);
        } else {
            VIEW.setArtistInputCorrect(false);
        }

        // Check title input
        boolean titleCorrect = checkTitleInformation(titleInput);
        if (titleCorrect) {
            VIEW.setTitleInputCorrect(true);
        } else {
            VIEW.setTitleInputCorrect(false);
        }

        // Check year input
        boolean yearCorrect = yearInput == currentSong.year;
        if (yearCorrect) {
            VIEW.setYearInputCorrect(true);
        } else {
            VIEW.setYearInputCorrect(false);
        }

        // Check song order
        boolean orderCorrect = checkSongOrder(songList);
        if (orderCorrect) {
            VIEW.setCardPlacementCorrect(true);
        } else {
            VIEW.setCardPlacementCorrect(false);
        }

        // Check if player gets song and chip
        boolean playerCorrect = false;
        switch (OPTIONS.gameMode) {

            // Classic: Add song if order is correct; Add chip if artist and title are correct
            case GameMode.CLASSIC -> {
                if (artistCorrect && titleCorrect) {
                    getCurrentPlayer().increaseHitmasterPoints();
                    sendObject("OPPONENT:CHIPS:ADD:1");

                    VIEW.addHitmasterChip();
                }

                playerCorrect = orderCorrect;
                if (playerCorrect) {
                    addSongToPlayer(getCurrentPlayer());
                }

                sendObject(new SongDTO(songList, colorIdxs, "OPPONENT:REVEAL:" + (orderCorrect ? "CORRECT" : "WRONG")));
            }

            // Advanced: Add song if order, artist and title are correct; No chips added
            case GameMode.ADVANCED -> {
                playerCorrect = orderCorrect && artistCorrect && titleCorrect;
                if (playerCorrect) {
                    addSongToPlayer(getCurrentPlayer());
                }

                sendObject(new SongDTO(songList, colorIdxs, "OPPONENT:REVEAL:" + (playerCorrect ? "CORRECT" : "WRONG")));
            }

            // Expert: Add song if order, artist, title and exact year input are correct; No chips added
            case GameMode.EXPERT -> {
                playerCorrect = orderCorrect && artistCorrect && titleCorrect && yearCorrect;
                if (playerCorrect) {
                    addSongToPlayer(getCurrentPlayer());
                }

                sendObject(new SongDTO(songList, colorIdxs, "OPPONENT:REVEAL:" + (playerCorrect ? "CORRECT" : "WRONG")));
            }

            // Fallback: Game Mode is not implemented yet or not existant
            default -> {
                Log.Error("Game Mode \"" + OPTIONS.gameMode.getName() + "\" is not implemented yet!");
                sendObject(new SongDTO(songList, colorIdxs, "OPPONENT:REVEAL:" + (playerCorrect ? "CORRECT" : "WRONG")));
            }
        }

        // Add chat message
        if (playerCorrect) {
            VIEW.addSuccessMessage(getCurrentPlayer().username + " guessed right!");
        } else {
            VIEW.addErrorMessage(getCurrentPlayer().username + " guessed wrong!");
        }

        return playerCorrect;
    }
    

    /**
     * Checks if current song is placed correctly inside list of Songs.
     * List should be sorted by release year.
     * If current song is not parts of list, returns false.
     * 
     * @param songList List of songs with {@code currentSong} in it.
     * @return true if currentSong is placed correctly; false if placed falsely or not found.
     */
    public boolean checkSongOrder(List<Song> songList) {
        // Search for currentSong in list
        int idx = -1;
        for (int i = 0; i < songList.size(); i++) {
            if (songList.get(i).id == currentSong.id) {
                idx = i;
                break;
            }
        }

        if (idx == -1) return false;

        // Check position
        if (songList.get(idx).equals(songList.getFirst()))
            return (songList.get(idx + 1).year >= songList.get(idx).year);

        if (songList.get(idx).equals(songList.getLast()))
            return (songList.get(idx - 1).year <= songList.get(idx).year);

        return (songList.get(idx - 1).year <= songList.get(idx).year && songList.get(idx + 1).year >= songList.get(idx).year);
    }

    /**
     * Checks if steal guess is correct.
     * @param cardList List of card elements.
     * @return Result.
     */
    public boolean checkStealOrder(List<Card> cardList) {
        // 1) Search for steal card (PlayerCard)
        int idx = -1;

        for (int i = 0; i < cardList.size(); i++) {
            if (cardList.get(i) instanceof PlayerCard) {
                idx = i;
                break;
            }
        }

        if (idx == -1) {
            Log.Error("No PlayerCard found while checking steal order!");
            return false;
        }

        // 2) Check if stealCard position is true
        if (cardList.get(idx).equals(cardList.getFirst()) && cardList.getFirst() instanceof SongCard songCard)
            return (songCard.song.year >= currentSong.year);

        if (cardList.get(idx).equals(cardList.getLast()) && cardList.getLast() instanceof SongCard songCard)
            return (songCard.song.year <= currentSong.year);

        if (cardList.get(idx - 1) instanceof SongCard songCardBefore && cardList.get(idx - 1) instanceof SongCard songCardAfter)
            return (songCardBefore.song.year <= currentSong.year && songCardAfter.song.year >= currentSong.year);

        Log.Error("Cards next to PlayerCard aren't Song Cards!");
        return false;
    }

    /**
     * Checks if user input of artist and song title are correct.
     * If input is correct and GameMode is classic, user receives one HM point.
     * @param artist User input of artist.
     * @param title User input of song title.
     * @return Comparison result.
     */
    public boolean checkSongInformation(String artist, String title) {
        if (compareArtist(artist, currentSong.artists) && compareTitle(title, currentSong.titles)) {
            if (OPTIONS.gameMode == GameMode.CLASSIC) {
                getCurrentPlayer().increaseHitmasterPoints();
                VIEW.addHitmasterChip();
                sendObject("OPPONENT:CHIPS:ADD:1");
            }
            return true;
        }

        return false;
    }

    public boolean checkArtistInformation(String artist) {
        return compareArtist(artist, currentSong.artists);
    }

    public boolean checkTitleInformation(String title) {
        return compareTitle(title, currentSong.titles);
    }

    /**
     * Compares if a String matches the artist name.
     * Ignores uppercase/lowercase, special characters and additional spacings.
     * @param input String to compare to artist name and alias.
     * @param artist String with artist input.
     * @return Comparison result.
     */
    private boolean compareArtist(String input, List<String> artists) {
        if (input == null || artists == null || artists.isEmpty())
            return false;

        String normalizedInput = normalizeText(input);

        for (String artist : artists) {
            if (normalizedInput.equals(normalizeText(artist)))
                return true;
        }

        return false;
    }

    /**
     * Compares if a String matches the song title.
     * Ignores uppercase/lowercase, special characters and additional spacings.
     * @param input String to compare to song title and alias.
     * @param song String with Song information.
     * @return Comparison result.
     */
    private boolean compareTitle(String input, List<String> titles) {
        if (input == null || titles == null || titles.isEmpty())
            return false;

        String normalizedInput = normalizeText(input);

        for (String title :  titles) {
            if (normalizedInput.equals(normalizeText(title))) 
                return true;
        }

        return false;
    }

    /**
     * Checks if player reached {@code OPTIONS.cardAmount} correct cards.
     * @param songList List of songs elements.
     * @return Win result.
     */
    public void checkForWin(List<Song> songList) {
        if (songList.size() >= OPTIONS.cardAmount) {
            VIEW.showWinnerPane(getCurrentPlayer());
            sendObject("OPPONENT:WIN");
        }
    }

    // #endregion

    // ==============================
    // #region Music Player Operations
    // ==============================

    public void togglePlayPause(Song song, boolean play) {
        if (!hasPlayer) return;

        if (play) {
            if (!MUSICPLAYER.play(song) && ((currentPlayerIdx == 0 && isHost) || (currentPlayerIdx == 1 && !isHost))) {
                VIEW.showSongNotAvailableDialog();
            } 
        } else {
            MUSICPLAYER.pause();
        }
    }

    public void seek5secForward() {
        if (!hasPlayer) return;
        
        MUSICPLAYER.seekForward5sec();
        this.sendObject(new SongDTO(currentSong, "SONG:FORWARD"));
    }

    public void seek5secBackward() {
        if (!hasPlayer) return;
        
        MUSICPLAYER.seekForward5sec();
        this.sendObject(new SongDTO(currentSong, "SONG:BACKWARD"));
    }

    public void restartCurrentSong() {
        if (!hasPlayer) return;
        
        MUSICPLAYER.restart(currentSong);
        this.sendObject(new SongDTO(currentSong, "SONG:RESTART"));
    }

    public String[] getAvailablePlayingDevices() {
        if (!hasPlayer) return null;
        
        return MUSICPLAYER.getAvailableDevices();
    }

    public String getCurrentPlayingDevice() {
        if (!hasPlayer) return null;
        
        return MUSICPLAYER.getCurrentDevice();
    }

    public void setPlayerDevice(String device) {
        if (!hasPlayer) return;
        
        MUSICPLAYER.setCurrentDevice(device);
    }

    public int getVolume() {
        if (!hasPlayer) return -1;
        
        return MUSICPLAYER.getVolume();
    }

    public void setVolume(int volume) {
        MUSICPLAYER.setVolume(volume);
    }

    // #endregion


    public GameOptions getGameOptions() {
        return OPTIONS;
    }

    public boolean isMultiplayer() {
        return MULTIPLAYER;
    }

    public Player getOpponentPlayer() {
        if (this.isLAN()) {
            if (isHost)
                return PLAYERS[1];

            return PLAYERS[0];
        }

        return this.getPreviousPlayer();
    }

    /**
     * Removes special characters (ä, é, î) and unnecessary spaces from String.
     * @param text Input String to normalize.
     * @return Normalized String.
     */
    public static String normalizeText(String text) {
        if (text == null) {
            return "";
        }

        // 1) To lowercase
        String lowercase = text.toLowerCase();

        // 2) Remove accents
        String normalized = Normalizer.normalize(lowercase, Normalizer.Form.NFD);

        // 3) Delete diacritics
        String noAccents = DIACRITICS.matcher(normalized).replaceAll("");

        // 4) Remove everything that's not a letter, a number or a space
        String cleanChars = SPECIAL_CHARS.matcher(noAccents).replaceAll("");

        // 5) Delete all spacings
        return cleanChars.replaceAll(" ", "");
    }

    public GameView getView() {
        return VIEW;
    }

    // ==============================
    // LAN connection methods
    // ==============================

    public synchronized void sendObject (Object object) {
        if (networkManager != null) {
            if (object instanceof SongDTO dto) {
                Log.Info("Sending object: " + object + " with purpose " + dto.purpose);
                networkManager.sendObject(object);
                return;
            }

            Log.Info("Sending object: " + object);
            networkManager.sendObject(object);
        }
    }

    public void handleNetworkCommand(String command) {
        String[] parts = command.split(":");
        String action = parts[0];

        switch (action) {

            // Received ping from client: Send back pong
            case "PING":
                pong(command);
            break;

            // Received pong from host: Save requiered time
            case "PONG":
                receivedPong(command);
            break;

            // Signal that Host is ready: Sets flag
            case "HOST_READY":
                hostReady.set(true);
            break;

            // Signal that Client is ready: Sets flag
            case "CLIENT_READY":
                clientReady.set(true);
            break;

            case "PLAYER_NEXT":
                switchToNextPlayer();

                if (isHost) 
                    addSongToView();
            break;

            // Update count of remaining cards in GameView
            // Called by host when initializing the game
            case "UPDATE_STACK":
                try {
                    remaining_cards = Integer.parseInt(parts[1]);
                    VIEW.setRemainingCards(remaining_cards);
                }
                catch (NumberFormatException e) {
                    Log.Error("Command \"UPDATE_STACK\" contains unvalid integer.");
                }
            break;

            case "TIMER":
                VIEW.setTimerForOpponent(OPTIONS.turnTime);
            break;

            // Displays current song in Opponent fan with a green border
            case "OPPONENT_RIGHT":
                VIEW.addSuccessMessage(this.getCurrentPlayer().username + " guessed right!");
                VIEW.paintOpponentCard(currentSong, "rgb(0, 255, 0)");
            break;

            // Displays current song in Opponent fan with a red border
            case "OPPONENT_WRONG":
                VIEW.addErrorMessage(this.getCurrentPlayer().username + " guessed wrong!");
                VIEW.paintOpponentCard(currentSong, "rgb(255, 0, 0)");
            break;

            case "OPPONENT_SOFT_SKIP":
                
            break;

            // Move card of opponent to discard pile
            case "OPPONENT_DISCARD":
                VIEW.addNewSongToDiscard(currentSong);
            break;

            // Add Hitmaster Chip to opponent pane
            case "OPPONENT_ADD_CHIP":
                PLAYERS[currentPlayerIdx].increaseHitmasterPoints();
                VIEW.addOpponentChip();
            break;

            // Decrase Hitmaster Chips in opponent pane by one
            case "OPPONENT_DECREASE_CHIP":
                PLAYERS[currentPlayerIdx].hitmasterPoints--;
                VIEW.removeOpponentChip();
            break;

            // Remove all Hitsmaster Chips in opponent pane
            case "OPPONENT_REMOVE_CHIPS":
                PLAYERS[currentPlayerIdx].hitmasterPoints = 0;
                VIEW.removeAllOpponentChips();
            break;

            // Shows the overlay pane to start a steal attempt on GameView
            case "OPPONENT_ASK_STEAL":
                VIEW.addInfoMessage(getCurrentPlayer().username + " placed their guess - Other players can now attempt to steal!");
                VIEW.showStealOverlay();
            break;

            // If steal action was available for opponent but they skipped,
            // continue with confirmation of own input.
            case "OPPONENT_STEAL_SKIP":
                VIEW.confirmInput();
            break;

            // Sets timer for opponent steal attempt and waits for opponent.
            case "OPPONENT_STEAL_START":
                this.getPreviousPlayer().hitmasterPoints--;
                VIEW.removeOpponentChip();
                VIEW.setTimerForOpponent(OPTIONS.stealTime);
            break;

            case "OPPONENT_STEAL_CORRECT":
                // TODO: Visual feedback and continue game
                Platform.runLater(() -> {
                    VIEW.confirmInput();
                    this.addSongToPlayer(this.getPreviousPlayer());
                });
            break;

            case "OPPONENT_STEAL_FALSE":
                // TODO: Visual feedback and continue game
                VIEW.confirmInput();
            break;

            case "OPPONENT_WIN":
                Platform.runLater(() -> WinnerPane.winnerDialog(VIEW, getCurrentPlayer()));
            break;

            case "INPUT":
                VIEW.inputReceived(parts[1], parts[2], parts[3]);
            break;

            case "OPPONENT":
                switch (parts[1]) {
                    // Skips the current song and places a new card on UI
                    case "SKIP":
                        VIEW.addInfoMessage(getCurrentPlayer().username + " skipped the song!");

                        PLAYERS[currentPlayerIdx].hitmasterPoints--;
                        VIEW.removeOpponentChip();

                        VIEW.paintOpponentCard(currentSong, "rgb(255, 0, 0)");
                        VIEW.addNewSongToDiscard(currentSong);

                        if (isHost) addSongToView(); 
                    break;

                    case "BYPASS":
                        VIEW.addInfoMessage(getCurrentPlayer().username + " skipped the song!");

                        VIEW.paintOpponentCard(currentSong, "rgb(255, 0, 0)");
                        VIEW.addNewSongToDiscard(currentSong);

                        if (isHost) addSongToView(); 
                    break;

                    case "CHIPS":
                        switch(parts[2]) {
                            case "ADD":
                                int toAdd = Integer.parseInt(parts[3]);
                                getCurrentPlayer().hitmasterPoints = getCurrentPlayer().hitmasterPoints + toAdd;
                                VIEW.addOpponentChips(toAdd);
                            break;

                            case "REMOVE":
                                int toRemove = Integer.parseInt(parts[3]);
                                getCurrentPlayer().hitmasterPoints = getCurrentPlayer().hitmasterPoints - toRemove;
                                VIEW.removeOpponentChips(toRemove);
                            break;
                        }
                    break;

                    case "WIN":
                        Platform.runLater(() -> WinnerPane.winnerDialog(VIEW, getCurrentPlayer()));
                    break;

                    case "DISCARD":
                        VIEW.addNewSongToDiscard(currentSong);
                    break;
                }
            break;

            case "CLIENT_FINISH_TURN":
                this.finishTurn();
            break;

            case "SONG":
                switch (parts[1]) {
                    case "PLAY":
                        this.togglePlayPause(currentSong, true);
                    break;

                    case "PAUSE":
                        this.togglePlayPause(currentSong, false);
                    break;

                    case "FORWARD":
                        this.seek5secForward();
                    break;

                    case "BACKWARD":
                        this.seek5secBackward();
                    break;

                    case "RESTART":
                        this.restartCurrentSong();
                    break;
                }
            break;

            case "CHAT":
                switch (parts[1]) {
                    case "PLAYER_MESSAGE":
                        String playerMessage = parts[2];
                        VIEW.addPlayerMessage(this.getOpponentPlayer(), playerMessage);
                    break;

                    case "PLAYER_GUESS":
                        String artistGuess = (parts.length > 2 && !parts[2].isEmpty())
                            ? "\"" + parts[2] + "\""
                            : "X";

                        String titleGuess = (parts.length > 3 && !parts[3].isEmpty())
                            ? "\"" + parts[3] + "\""
                            : "X";

                        VIEW.addPlayerMessage(this.getOpponentPlayer(), "ARTIST: " + artistGuess + "\nTITLE: " + titleGuess);
                    break;
                }
            break;

            case "WINNER":
                for (Player player : PLAYERS) {
                    if (player.uuid.equals(parts[1])) {
                        VIEW.showWinnerPane(player);
                        return;
                    }
                }
                VIEW.showWinnerPane(null);
            break;

            case "EXIT":
                VIEW.addErrorMessage(PLAYERS[1].username + " left the game.");
            break;
        }
    }

    private void initializeNetworkListener() {
        if (networkManager != null) {
            networkManager.setListener(receivedObj -> {
                if (receivedObj instanceof String command) {
                    Log.Info("Received " + command);
                    handleNetworkCommand(command);
                    return;
                } 

                if (receivedObj instanceof SongDTO receivedDTO) {
                    
                    Log.Info("Received " + receivedDTO.toSong() + " with purpose " + receivedDTO.purpose);

                    String[] parts = receivedDTO.purpose.split(":");
                    String action = parts[0];

                    switch (action) {
                        case "OPPONENT":
                            switch (parts[1]) {
                                case "REVEAL":
                                    VIEW.setTimerForOpponent(3);
                                    if (parts[2].equals("CORRECT")) {
                                        PLAYERS[currentPlayerIdx].songs.clear();

                                        // TODO: Check if can be done without list and just insert
                                        for (SongDTO dto : receivedDTO.songList) {
                                            PLAYERS[currentPlayerIdx].songs.add(dto.toSong());
                                        }

                                        VIEW.updateOpponentCards(PLAYERS[currentPlayerIdx].songs, receivedDTO.colorIdxs);

                                        VIEW.addSuccessMessage(this.getCurrentPlayer().username + " guessed right!");
                                        VIEW.paintOpponentCard(currentSong, "rgb(0, 255, 0)");
                                        return;
                                    }
                                    else if (parts[2].equals("WRONG")) {
                                        Platform.runLater(() -> {
                                            LinkedList<Song> transferedSongs = new LinkedList<>();

                                            for (SongDTO dto : receivedDTO.songList) {
                                                transferedSongs.add(dto.toSong());
                                            }

                                            VIEW.updateOpponentCards(transferedSongs, receivedDTO.colorIdxs);

                                            VIEW.addErrorMessage(getCurrentPlayer().username + " guessed wrong!");
                                            VIEW.paintOpponentCard(currentSong, "rgb(255, 0, 0)");
                                        });
                                        return;
                                    }
                                break;
                                    
                                case "MOVE":
                                    Platform.runLater(() -> {
                                        LinkedList<Song> transferedSongs = new LinkedList<>();

                                        for (SongDTO dto : receivedDTO.songList) {
                                            transferedSongs.add(dto.toSong());
                                        }

                                        VIEW.updateOpponentCards(transferedSongs, receivedDTO.colorIdxs);
                                    });
                                return;
                            }
                        break;
                    }

                    Song receivedSong = receivedDTO.toSong();
                    
                    Platform.runLater(() -> {
                        switch (receivedDTO.purpose) {
                            case "CLIENT_STRIP":
                                PLAYERS[1].songs.add(receivedSong); //TODO: Check if idx is correct
                                VIEW.addToCardStrip(receivedSong, receivedDTO.colorIdx);

                                remaining_cards--;
                                VIEW.setRemainingCards(remaining_cards);
                            break;
                                
                            case "OPPONENT_PANE":
                                PLAYERS[0].songs.add(receivedSong);
                                VIEW.addOpponentCard(receivedSong, receivedDTO.colorIdx);

                                remaining_cards--;
                                VIEW.setRemainingCards(remaining_cards);
                            break;

                            case "CURRENT":
                                currentSong = receivedSong;
                                remaining_cards--;
                                VIEW.setRemainingCards(remaining_cards);
                            break;

                            case "CARD":
                                currentSong = receivedSong;
                                VIEW.addToCardStack(currentSong);
                            break;
                                
                            default:
                                Log.Error("Received SongDTO with invalid purpose.");
                            break;
                        }
                    });
                }
            });
        }
    }

    /**
     * Handles changes in user's card strip.
     * Skipped, if no changes in strip where made.
     * 
     * @param songs List of songs for each card inside user's card strip.
     * @param colorIdxs List of color indexes for each card inside user's card strip.
     */
    public void handleCardMove(List<Song> songs, List<Integer> colorIdxs) {
        if (songs.isEmpty() || colorIdxs.isEmpty()) return;
        if (colorIdxs.size() < songs.size()) return;

        if (currentSongsInStrip.equals(songs)) {
            return;
        }
        currentSongsInStrip = songs;

        if (networkManager != null) {
            sendObject(new SongDTO(songs, colorIdxs, "OPPONENT:MOVE"));
        }
    }

    // ========== STEAL ACTIONS ==========

    /**
     * Sends a command to start steal timer to the opponent player.
     * If opponent doesn't have enough Hitmaster chips to attempt a steal,
     * continues with reveal of the guess instead.
     */
    public void startStealTimer() {
        if (MULTIPLAYER && this.isLAN() && this.getPreviousPlayer().hitmasterPoints > 0) {
            this.sendObject("OPPONENT_ASK_STEAL");
        }
        else {
            Log.Info("Not enough points!");
            VIEW.confirmInput();
        }
    }

    /**
     * Starts a steal action for the currently inactive player.
     * If inactive player doesn't have any hitmaster points the action gets skipped.
     * Removes a chip from the inactive player and opens the steal window.
     */
    public void startStealAction() {
        // 1) Check if player got enough points to attempt a steal
        if (this.getPreviousPlayer().hitmasterPoints < 1) {
            this.sendObject("STEAL_SKIP");
            return;
        }

        // 2) Remove a hitmaster chip
        this.getPreviousPlayer().hitmasterPoints--;
        VIEW.removeHitmasterChip();

        // 3) Send command to other player
        this.sendObject("OPPONENT_STEAL_START");

        // 4) Open steal view
        Platform.runLater(() -> {
            StealView stealView = new StealView(this, VIEW.getCardOverlay() ,getPreviousPlayer());
            stealView.setStripCards(VIEW.getOpponentPane().getSongs());
            stealView.showAndWait((Stage) VIEW.getScene().getWindow());
        });
    }

    public void confirmStealAction(List<Card> cards, int placedIdx) {
        // 1) Check if guess was made
        if (placedIdx == -1) {
            this.sendObject("OPPONENT_STEAL_FALSE");
            return;
        }

        handleCardMove(VIEW.getSongsFromStrip(), VIEW.getColorIdxsFromStrip());
        boolean correctSteal;

        // 2) Check position of steal guess
        if (placedIdx == 0 && cards.get(placedIdx + 1) instanceof SongCard songCard) {
            correctSteal = (currentSong.year <= songCard.song.year);
        }
        else if (placedIdx == cards.size() - 1 && cards.get(placedIdx - 1) instanceof SongCard songCard) {
            correctSteal = (currentSong.year >= songCard.song.year);
        }
        else if (cards.get(placedIdx - 1) instanceof SongCard songCardBefore && cards.get(placedIdx + 1) instanceof SongCard songCardAfter) {
            correctSteal = (currentSong.year >= songCardBefore.song.year) && (currentSong.year <= songCardAfter.song.year);
        }
        else {
            Log.Error("Couldn't check result of steal card placement.");
            correctSteal = false;
        }

        // 4) Add song to player's song list if guess was correct
        //! BUG: Both could be correct (if song was 2005 and both place it next to 2005)
        if (correctSteal) {
            this.addSongToPlayer(this.getPreviousPlayer());
            Platform.runLater(() -> {
                VIEW.addToCardStack(currentSong);
                VIEW.insertCardIntoStrip(true);
            });
        }

        // 3) Send result to opponent
        this.sendObject(correctSteal ? "OPPONENT_STEAL_CORRECT" : "OPPONENT_STEAL_FALSE");

        // 4) Display result on own view
        // TODO
    }

    /**
     * End the current player's turn.
     * Switches to the next player in Player array and adds a new card to their GameView.
     * If LAN game is active, sends commands to the connected player to switch player, add a new card and finish the turn.
     * Called when player made their guess or player run out of time.
     */
    public void finishTurn() {
        VIEW.stopTimer();

        // ----- HOST & SINGLEPLAYER LOGIC -----
        if (isHost) {
            // 1) Update Card Strip
            this.handleCardMove(VIEW.getSongsFromStrip(), VIEW.getColorIdxsFromStrip());

            // 2) Change active player
            this.switchToNextPlayer();
            this.sendObject("PLAYER_NEXT");

            // 3) Place new SongCard on GameView
            this.addSongToView(); // Method sends an Object
        }

        // ----- CLIENT LOGIC -----
        else {
            if (PLAYERS[currentPlayerIdx].role.equals(Player.Role.CLIENT)) {
                this.handleCardMove(VIEW.getSongsFromStrip(), VIEW.getColorIdxsFromStrip());
                this.sendObject("CLIENT_FINISH_TURN");
            }
        }
    }

    public boolean isLAN() {
        return networkManager != null;
    }

    // ==============================
    // #region Ping Operations
    // ==============================

    private void startPingSystem() {
        pingScheduler.scheduleAtFixedRate(() -> {
            checkPingTimeout();
            if (pendingPingId == -1) ping();
        }, 0, PING_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    private void ping() {
        if (pendingPingId != -1) return;

        pendingPingId = ++pingId;
        pingSentAt = System.nanoTime();

        sendObject("PING:" + pendingPingId);
    }

    private void pong(String message) {
        String id = message.substring("PING:".length());
        sendObject("PONG:" + id);
    }

    private void receivedPong(String message) {
        long receivedId = Long.parseLong(message.substring("PONG:".length()));

        if (receivedId != pendingPingId) return;

        long elapsed = System.nanoTime() - pingSentAt;
        currentPing = (int) (elapsed / 1_000_000);

        pendingPingId = -1;

        VIEW.setPing(currentPing);
    }

    private void checkPingTimeout() {
        if (pendingPingId == -1) return;

        long elapsed = System.nanoTime() - pingSentAt;
        long timeout = TimeUnit.MILLISECONDS.toNanos(PING_TIMEOUT_MS);

        if (elapsed >= timeout) {
            pendingPingId = -1;
            VIEW.setPingDisconnected();
        }
    }

    private void stopPingSystem() {
        pingScheduler.shutdownNow();
    }

    // #endregion

    public void stopAllTasks() {
        stopPingSystem();
        VIEW.stopTimer();

        if (networkManager != null) networkManager.closeConnection();
    }
}
