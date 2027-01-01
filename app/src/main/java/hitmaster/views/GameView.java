package hitmaster.views;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

import hitmaster.GameLogic;
import hitmaster.design.Card;
import hitmaster.design.CardStripPane;
import hitmaster.design.ChatPane;
import hitmaster.design.ChipPane;
import hitmaster.design.DiscardPile;
import hitmaster.design.PingDisplay;
import hitmaster.design.PlayerCard;
import hitmaster.design.PlayerPane;
import hitmaster.design.SongCard;
import hitmaster.design.StealOverlayPane;
import hitmaster.design.StyleDialog;
import hitmaster.design.UiBuilder;
import hitmaster.design.WinnerPane;
import hitmaster.models.GameMode;
import hitmaster.models.Player;
import hitmaster.models.Song;
import hitmaster.services.CardColor;
import hitmaster.services.Navigation;
import hitmaster.services.SvgParser;
import hitmaster.services.Timer;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

public class GameView extends BorderPane {

    private final int CONTROLS_HEIGHT = 15;

    private final GameLogic GAME;
    private final Pane OVERLAY;

    private Timer timerUnit;
    private boolean isStealing = false;

    private PauseTransition inputDebounce;

    // ===== UI Elements =====

    // --- Top Bar ---
    private final Button EXIT;
    private final PingDisplay PING;
    private final Label CURRENT_PLAYER;
    private final Label TIMER;
    private final Button SETTINGS;

    private final ChatPane CHAT;
    private final CardStripPane STRIP;
    private final DiscardPile DISCARD_PILE;
    private final ChipPane CHIP_PANE;
    private final TextField ARTIST;
    private final TextField TITLE;
    private final TextField YEAR;

    private final Button SUBMIT;
    private final Button PLAYPAUSE;
    private final Button BACKWARD;
    private final Button FORWARD;
    private final Button RESTART;
    private final Button SKIP;
    private final Button INSERT;

    private final ImageView PILE_IMAGE;
    private final Label REMAINING_CARDS;

    private SongCard currentCard;
    private PlayerCard stealCard = new PlayerCard(null);

    private final PlayerPane PLAYER_PANE;

    // ==============================
    // #region CONSTRUCTOR
    // ==============================

    public GameView(GameLogic game) {
        this.GAME = game;

        final double CONTROLS_WIDTH = 320;
        final double PADDING = 15;

        // ===== EXIT BUTTON =====
        EXIT = new Button();
        EXIT.getStyleClass().add("clickable-icon");
        EXIT.setTooltip(new Tooltip("Exit"));
        EXIT.setGraphic(SvgParser.streamToColoredSvgIcon(
            getClass().getResourceAsStream("/icons/exit.svg"),
            "-tertiary-brush"
        ));
        EXIT.resize(CONTROLS_HEIGHT, CONTROLS_HEIGHT);

        EXIT.setOnAction(e -> {
            openExitDialog();
        });

        // ===== PING =====
        PING = new PingDisplay(50, 100);

        // ===== CURRENT PLAYER =====
        CURRENT_PLAYER = new Label("Current Player");
        CURRENT_PLAYER.setStyle("-fx-text-fill: -tertiary-brush");

        // ===== TIMER LABEL =====
        HBox timerBox = new HBox(5);
        timerBox.setAlignment(Pos.CENTER);

        timerBox.getChildren().add(SvgParser.streamToColoredSvgIcon(
            getClass().getResourceAsStream("/icons/timer.svg"),
            "-tertiary-brush"
        ));

        TIMER = new Label("00:00");
        TIMER.setStyle("-fx-text-fill: -tertiary-brush");

        timerBox.getChildren().add(TIMER);

        // ===== SETTINGS BUTTON =====
        SETTINGS = new Button();
        SETTINGS.getStyleClass().add("clickable-icon");
        SETTINGS.setTooltip(new Tooltip("Settings"));
        SETTINGS.setGraphic(SvgParser.streamToColoredSvgIcon(
            getClass().getResourceAsStream("/icons/settings.svg"),
            "-tertiary-brush"
        ));

        // ===== CHAT =====
        CHAT = new ChatPane(GAME);
        CHAT.addInfoMessage("Welcome to Hitmaster!");
        VBox.setVgrow(CHAT, Priority.ALWAYS);

        // ===== DISCARD PILE =====
        DISCARD_PILE = new DiscardPile();

        // ===== INPUTS =====
        ARTIST = new TextField();
        ARTIST.setPromptText("Artist...");

        TITLE = new TextField();
        TITLE.setPromptText("Title...");

        YEAR = new TextField();
        YEAR.setPromptText("Year...");
        YEAR.setTextFormatter(UiBuilder.getNumberFormatter(4));
        YEAR.setVisible(GAME.getGameOptions().gameMode == GameMode.EXPERT);
        YEAR.setManaged(GAME.getGameOptions().gameMode == GameMode.EXPERT);

        TextField[] textFields = {ARTIST, TITLE, YEAR};
        if (GAME.isLAN()) {

            inputDebounce = new PauseTransition(Duration.millis(500));
            inputDebounce.setOnFinished(e -> inputTyped());

            for (TextField textField : textFields) {
                textField.textProperty().addListener(
                    (observable, oldValue, newValue) -> {
                        inputDebounce.playFromStart();
                    }
                );
            }
        }

        SUBMIT = new Button("Submit");
        SUBMIT.getStyleClass().add("primary-button");
        SUBMIT.setMaxWidth(Double.MAX_VALUE);
        SUBMIT.setOnAction(e -> {
            if (!isStealing) {
                startStealTime();
            }
            else {
                checkStealGuess();
            }
        });

        VBox inputs = new VBox(8, ARTIST, TITLE, YEAR, SUBMIT);

        // ===== MEDIA CONTROL =====
        BACKWARD = new Button("⏮");
        PLAYPAUSE = new Button("►");
        FORWARD = new Button("⏭");
        RESTART = new Button("↺");
        SKIP = new Button("Skip");
        INSERT = new Button("Insert");

        BACKWARD.setOnAction(e -> { GAME.seek5secBackward(); GAME.sendObject("SONG:BACKWARD"); } );
        PLAYPAUSE.setOnAction(e -> { playPause(); });
        FORWARD.setOnAction(e -> { GAME.seek5secForward(); GAME.sendObject("SONG:FORWARD"); });
        RESTART.setOnAction(e -> { GAME.restartCurrentSong(); GAME.sendObject("SONG:RESTART"); });
        SKIP.setOnAction(e -> { if (GAME.getChipCountOfCurrentPlayer() >= 1) GAME.skipSong(true); });
        INSERT.setOnAction(e -> { if (GAME.getChipCountOfCurrentPlayer() >= 3) GAME.claimSong(); });

        setInputsEnabled(false);

        HBox mediaRow = new HBox(15, BACKWARD, PLAYPAUSE, FORWARD, RESTART, SKIP, INSERT);
        mediaRow.setAlignment(Pos.CENTER);

        ComboBox<String> deviceDropdown = new ComboBox<>();
        deviceDropdown.getStyleClass().add("modern-dropdown");
        deviceDropdown.setPromptText("Device...");
        deviceDropdown.setPrefWidth(130);

        String[] devices = GAME.getAvailablePlayingDevices();
        if (devices != null) {
            deviceDropdown.getItems().addAll(devices);
            deviceDropdown.getSelectionModel().select(GAME.getCurrentPlayingDevice());
        }
        else {
            deviceDropdown.setDisable(true);
        }

        deviceDropdown.setOnAction(e -> { GAME.setPlayerDevice(deviceDropdown.getValue()); });

        int vol = GAME.getVolume();
        Slider volumeSlider = new Slider(0, 100, vol >= 0 ? vol : 0);

        if (vol == -1) volumeSlider.setDisable(true);
        
        volumeSlider.getStyleClass().add("modern-slider");
        volumeSlider.setOnMouseReleased(e -> { GAME.setVolume((int) volumeSlider.getValue()); });
        HBox.setHgrow(volumeSlider, Priority.ALWAYS);

        HBox audioRow = new HBox(12, deviceDropdown, volumeSlider);
        audioRow.setAlignment(Pos.CENTER_LEFT);

        // ===== CHIPS =====
        CHIP_PANE = new ChipPane();
        addHitmasterChips(GAME.getGameOptions().startChips);

        // ===== CARD OVERLAY =====
        OVERLAY = new Pane();
        OVERLAY.setManaged(false);
        OVERLAY.setPickOnBounds(false);

        OVERLAY.prefWidthProperty().bind(widthProperty());
        OVERLAY.prefHeightProperty().bind(heightProperty());

        OVERLAY.widthProperty().addListener((obs, oldVal, newVal) -> {
            if (currentCard!= null) keepCardInBounds(currentCard);
        });

        OVERLAY.heightProperty().addListener((obs, oldVal, newVal) -> {
            keepCardInBounds(currentCard);
        });

        getChildren().add(OVERLAY);

        // ===== CARD STRIP =====
        STRIP = new CardStripPane(GAME, OVERLAY);
        STRIP.setPrefHeight(200);

        BorderPane stripPadding = new BorderPane();
        stripPadding.setPadding(new Insets(PADDING));
        stripPadding.setCenter(STRIP);

        setBottom(stripPadding);

        // ===== CARD PILE =====
        BorderPane cardPile = new BorderPane();
        cardPile.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);

        Image imageFile = new Image(getClass().getResourceAsStream("/cardDesign.png"));
        PILE_IMAGE = new ImageView(imageFile);

        double targetWidth = 150;
        double targetHeight = targetWidth * (imageFile.getHeight() / imageFile.getWidth());

        PILE_IMAGE.setFitWidth(targetWidth);
        PILE_IMAGE.setFitHeight(targetHeight);
        PILE_IMAGE.setPreserveRatio(true);
        PILE_IMAGE.setPickOnBounds(true);

        Rectangle clip = new Rectangle(targetWidth, targetHeight);
        clip.setArcWidth(20); 
        clip.setArcHeight(20);
        PILE_IMAGE.setClip(clip);

        REMAINING_CARDS = new Label("0 cards left");
        REMAINING_CARDS.setStyle("-fx-text-fill: black; -fx-font-weight: bold;");

        VBox cardPileLayout = new VBox(5, PILE_IMAGE, REMAINING_CARDS);
        cardPileLayout.setStyle("-fx-alignment: center;");

        cardPile.setCenter(cardPileLayout);

        double totalPileHeight = targetHeight + 25;
        cardPile.setPrefSize(targetHeight, totalPileHeight);

        // ===== BUILD UI =====
        HBox topBar = new HBox();
        topBar.setStyle(
            "-fx-background-color: -fx-primary-accent-brush;" + 
            "-fx-text-fill: -fx-tertiary-brush;"
        );

        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(3, 8, 3, 8));

        // EXIT -> PING -> CURRENT_PLAYER -> timerBox -> SETTINGS
        topBar.getChildren().addAll(
            EXIT, getHorizontalSpacer(),
            PING, getHorizontalSpacer(),
            CURRENT_PLAYER, getHorizontalSpacer(),
            timerBox, getHorizontalSpacer(),
            SETTINGS
        );

        setTop(topBar);


        VBox leftSidebar = new VBox(15);
        leftSidebar.setPadding(new Insets(PADDING, 0, 0, PADDING));
        leftSidebar.setAlignment(Pos.TOP_LEFT);

        PLAYER_PANE = new PlayerPane();
        PLAYER_PANE.setMinWidth(0);
        PLAYER_PANE.setMaxWidth(Double.MAX_VALUE);
        PLAYER_PANE.setPrefWidth(Region.USE_COMPUTED_SIZE);

        PLAYER_PANE.setVisible(false);
        PLAYER_PANE.setManaged(false);

        VBox leftElements = new VBox(15);
        leftElements.setAlignment(Pos.BOTTOM_LEFT);
        leftElements.getChildren().addAll(cardPile, DISCARD_PILE);

        leftSidebar.getChildren().addAll(
            PLAYER_PANE,
            getVerticalSpacer(),
            leftElements
        );

        setLeft(leftSidebar);

        VBox controlPanel = new VBox(15, inputs, mediaRow, audioRow);

        VBox rightSidebar = new VBox(15);
        rightSidebar.setPrefWidth(CONTROLS_WIDTH);
        rightSidebar.setPadding(new Insets(PADDING, PADDING, 0, 0));
        rightSidebar.setAlignment(Pos.TOP_CENTER);
        rightSidebar.getChildren().addAll(CHAT, CHIP_PANE, controlPanel);
        setRight(rightSidebar);

        leftSidebar.setMinWidth(0);
        leftSidebar.setMaxWidth(Double.MAX_VALUE);

        leftSidebar.prefWidthProperty().bind(
            widthProperty().subtract(rightSidebar.widthProperty())
        );

        OVERLAY.toFront();
        
        Platform.runLater(this::requestFocus);
    }

    // #endregion

    //#region UI OPERATIONS

    /**
     * Enables or disables all input methods for Player that owns this view.
     * @param enabled Boolean if inputs should be enabled or not.
     */
    private void setInputsEnabled(boolean enabled) {
        ARTIST.setDisable(!enabled);
        TITLE.setDisable(!enabled);
        YEAR.setDisable(!enabled);

        SUBMIT.setDisable(!enabled);
        PLAYPAUSE.setDisable(!enabled);
        BACKWARD.setDisable(!enabled);
        FORWARD.setDisable(!enabled);
        RESTART.setDisable(!enabled);
        SKIP.setDisable(!enabled);
        INSERT.setDisable(!enabled);
    }

    // ==============================
    // Card Operations
    // ==============================

    /**
     * Adds a new song as SongCard frame.
     * Animates Card from Card Pile to center.
     * Current player can move the card freely and place it in their Card Strip.
     * @param song Song to add as new SongCard.
     */
    public void addToCardStack(Song song) {
        // 1) Reset borders of opponent cards from previous move
        if (GAME.isLAN()) resetOpponentCard();

        // 2) Create a new SongCard
        SongCard card = new SongCard(this, song);

        Platform.runLater(() -> {
            // 3) Add & Animate SongCard from Pile to Center
            Point2D sceneCoords = PILE_IMAGE.localToScene(0, 0);
            Point2D localCoords = OVERLAY.sceneToLocal(sceneCoords);

            if (localCoords != null) {
                card.setLayoutX(localCoords.getX());
                card.setLayoutY(localCoords.getY());
            }

            currentCard = card;

            OVERLAY.getChildren().add(currentCard);
            currentCard.toFront();

            double targetX = (OVERLAY.getWidth() - currentCard.getBoundsInLocal().getWidth()) / 2.0;
            double targetY = (OVERLAY.getHeight() - currentCard.getBoundsInLocal().getHeight()) / 2.0;

            Timeline timeline = new Timeline();

            KeyValue kvX = new KeyValue(currentCard.layoutXProperty(), targetX);
            KeyValue kvY = new KeyValue(currentCard.layoutYProperty(), targetY);
            
            KeyFrame kf = new KeyFrame(Duration.millis(600), kvX, kvY);
            timeline.getKeyFrames().add(kf);
            
            timeline.setOnFinished(e -> {
                keepCardInBounds(currentCard);
            });
        
            timeline.play();

            setInputsEnabled(true);
            initializeNewTimer();

            STRIP.registerExternalCard(currentCard);
        });
    }

    /**
     * Adds a song as SongCard to Card Strip.
     * Used at the beginning of the game to give players their first card.
     * @param song Song to place in Card Strip as SongCard.
     */
    public CardColor addToCardStrip(Song song) {
        SongCard card = new SongCard(this, song);
        card.showFront();
        STRIP.addCard(card);

        return card.color;
    }

    public void addToCardStrip(Song song, int colorIdx) {
        SongCard card = new SongCard(this, song, colorIdx);
        card.showFront();
        STRIP.addCard(card);
    }

    /**
     * Inserts current card into current player's Card Strip.
     * Automatically sorts the Card Strip by Release Year.
     */
    public void insertCardIntoStrip(boolean showFront) {
        Platform.runLater(() -> {
            STRIP.addCardSorted(currentCard, currentCard.song.year);
            currentCard.setDraggable(false);

            if (showFront) currentCard.showFront();

            GAME.handleCardMove(songCardsToSongs(STRIP.getCards()), STRIP.getCardColors());
        });
    }

    /**
     * Adds a song as a SongCard to discard pile.
     * Directly shows Card front.
     * @param song Song to put in discard Pile.
     */
    public void addNewSongToDiscard(Song song) {
        Platform.runLater(() -> {
            final SongCard wrongCard = new SongCard(this, song);

            double sceneX = wrongCard.localToScene(0, 0).getX();
            double sceneY = wrongCard.localToScene(0, 0).getY();
            Point2D localPos = this.sceneToLocal(sceneX, sceneY);

            STRIP.removeCard(wrongCard, false);
            if (wrongCard.getParent() != this) {
                this.getChildren().add(wrongCard);
            }
            wrongCard.setLayoutX(localPos.getX());
            wrongCard.setLayoutY(localPos.getY());
            wrongCard.setTranslateX(0);
            wrongCard.setTranslateY(0);
            wrongCard.toFront();

            wrongCard.showFront();

            DISCARD_PILE.setDiscardedCard(wrongCard);
        });
    }

    /**
     * Marks current SongCard as wrong and moves it to discard pile without taking any other action.
     * Game will continue without player switch.
     */
    public void skipCard() {
        if (currentCard == null)
            return;

        Platform.runLater(() -> {
            currentCard.showFront();
            currentCard.setBorderColor("rgb(255, 0, 0)");

            final SongCard wrongCard = this.currentCard; 
    
            if (wrongCard == null) return;

            double sceneX = wrongCard.localToScene(0, 0).getX();
            double sceneY = wrongCard.localToScene(0, 0).getY();
            
            Point2D localPos = this.sceneToLocal(sceneX, sceneY);

            STRIP.removeCard(wrongCard, false); 

            if (wrongCard.getParent() != this) {
                this.getChildren().add(wrongCard);
            }

            wrongCard.setLayoutX(localPos.getX());
            wrongCard.setLayoutY(localPos.getY());
            wrongCard.setTranslateX(0);
            wrongCard.setTranslateY(0);
            wrongCard.toFront();

            DISCARD_PILE.discardCard(wrongCard);
        });
    }

    /**
     * Keeps a Card object in bounds of frame.
     * Called when Card gets dragged or frame gets resized.
     * @param card Card object to keep in bounds.
     */
    public void keepCardInBounds(Card card) {
        if (card == null) return;

        double cardWidth = card.getBoundsInParent().getWidth();
        double cardHeight = card.getBoundsInParent().getHeight();

        double maxX = Math.max(0, OVERLAY.getWidth() - cardWidth);
        double maxY = Math.max(0, OVERLAY.getHeight() - cardHeight);

        card.setLayoutX(Math.clamp(card.getLayoutX(), 0, maxX));
        card.setLayoutY(Math.clamp(card.getLayoutY(), 0, maxY));
    }

    public Pane getCardOverlay() {
        return OVERLAY;
    }

    /**
     * Sets counter for remaining cards below Card Pile.
     * @param remainingCards Cards left in queue.
     */
    public void setRemainingCards(int remainingCards) {
        Platform.runLater(() -> REMAINING_CARDS.setText(remainingCards + " cards left"));
    }

    public void setCurrentPlayer(Player player) {
        Platform.runLater(() -> CURRENT_PLAYER.setText(player.username + " is taking their guess!"));
    }

    public void setRemainingTime(int seconds) {
        int minutes = seconds / 60;
        int secs = seconds % 60;

        TIMER.setText(String.format("%02d:%02d", minutes, secs));
    }

    // ==============================
    // Timer Operations
    // ==============================

    /**
     * Starts a new timer with starting time being the Move Time of game round.
     * After times finished, inputs of player will be confirmed like they are at the end of timer.
     */
    private void initializeNewTimer() {
        this.stopTimer();

        timerUnit = new Timer(GAME.getGameOptions().turnTime);
        timerUnit.start(
            () -> Platform.runLater(() -> 
                setRemainingTime(timerUnit.getRemainingSeconds())
            ),
            () -> Platform.runLater(() -> {
                this.confirmInput();
            })
        );
    }

    /**
     * Sets a visiual timer that won't do any action after timer finished.
     * @param time Starting time for timer.
     */
    public void setTimerForOpponent(int time) {
        if (timerUnit != null)
            timerUnit.stop();

        timerUnit = new Timer(time);
        timerUnit.start(
            () -> Platform.runLater(() ->
                setRemainingTime(timerUnit.getRemainingSeconds())
            ),
            () -> Platform.runLater(() -> {
                //
            })
        );
    }

    /**
     * Stops the current timer.
     * Action that was given as parameter for end of timer will be ignored.
     */
    public void stopTimer() {
        if (timerUnit != null)
            timerUnit.stop();
    }

    // ==============================
    // Chip Operations
    // ==============================

    /**
     * Adds a new Hitmaster Chip to chip pane of the current player.
     */
    public void addHitmasterChip() {
        Platform.runLater(() -> CHIP_PANE.addChip());
    }

    private void addHitmasterChips(int toAdd) {
        for (int i = 0; i < toAdd; i++) {
            Platform.runLater(() -> CHIP_PANE.addChip());
        }
    }

    /**
     * Removes a Hitmaster Chip from chip pane of the current player.
     */
    public void removeHitmasterChip() {
        Platform.runLater(() -> CHIP_PANE.removeChip());
    }

    public void removeHitmasterChips(int toRemove) {
        for (int i = toRemove; i > 0; i--) {
            Platform.runLater(() -> CHIP_PANE.removeChip());
        }
    }

    /**
     * Removes ALL Hitmaster chips from chip pane of the current player.
     */
    public void removeAllHitmasterChips() {
        while (CHIP_PANE.getActiveChipsCount() > 0) {
            CHIP_PANE.removeChip();
        }
    }

    // ==============================
    // Chat Operations
    // ==============================

    /**
     * Adds a new info message to ChatPane.
     * @param message Content of info message.
     */
    public void addInfoMessage(String message) {
        Platform.runLater(() -> CHAT.addInfoMessage(message));
    }

    /**
     * Adds a success message to ChatPane.
     * @param message Content of success message.
     */
    public void addSuccessMessage(String message) {
        Platform.runLater(() -> CHAT.addSuccessMessage(message));
    }

    /**
     * Adds a new error message to ChatPane.
     * @param message Content of error message.
     */
    public void addErrorMessage(String message) {
        Platform.runLater(() -> CHAT.addErrorMessage(message));
    }

    /**
     * Adds a new player message to ChatPane.
     * @param player Owner of message.
     * @param message Content of player message.
     */
    public void addPlayerMessage(Player player, String message) {
        Platform.runLater(() -> CHAT.addPlayerMessage(player, message));
    }

    // ==============================
    // Get Operations
    // ==============================

    public List<Song> getSongsFromStrip() {
        ArrayList<Song> songsFromStrip = new ArrayList<>();

        for (Card card : STRIP.getCards()) {
            if (card instanceof SongCard songCard && songCard.isShowingFront) {
                songsFromStrip.add(songCard.song);
            }
            else {
                songsFromStrip.add(new Song());
            }
        }

        return songsFromStrip;
    }

    /**
     * Gets and returns all SongCards from Card Strip.
     * @return All SongCard from Card Strip.
     */
    public List<Card> getCardsFromStrip() {
        return STRIP.getCards();
    }

    public List<Integer> getColorIdxsFromStrip() {
        return STRIP.getCardColors();
    }

    //#endregion

    //#region GAME OPERATIONS

    /**
     * Toggles playing status for the current song.
     * Updates all play/pause buttons on the UI.
     */
    public void playPause() {
        currentCard.isPlaying = !currentCard.isPlaying;

        PLAYPAUSE.setText(currentCard.isPlaying ? "⏸" : "►");

        currentCard.togglePlayPause();
        GAME.togglePlayPause(currentCard.song, currentCard.isPlaying);
        GAME.sendObject(currentCard.isPlaying ? "SONG:PLAY" : "SONG:PAUSE");
    }

    public void setArtistInputCorrect(Boolean isCorrect) {
        if (isCorrect == null) {
            ARTIST.setStyle("");
            ARTIST.clear();
            ARTIST.setEditable(true);
        }
        else if (isCorrect == true) {
            ARTIST.setStyle("-fx-border-color: -green;");
            
        }
        else {
            ARTIST.setStyle("-fx-border-color: -red;");
        }
    }

    public void setTitleInputCorrect(Boolean isCorrect) {
        if (isCorrect == null) {
            TITLE.setStyle("");
            TITLE.clear();
            TITLE.setEditable(true);
        }
        else if (isCorrect == true) {
            TITLE.setStyle("-fx-border-color: -green;");
            
        }
        else {
            TITLE.setStyle("-fx-border-color: -red;");
        }
    }

    public void setYearInputCorrect(Boolean isCorrect) {
        if (!YEAR.isManaged()) return;

        if (isCorrect == null) {
            YEAR.setStyle("");
            YEAR.clear();
            YEAR.setEditable(true);
        }
        else if (isCorrect == true) {
            YEAR.setStyle("-fx-border-color: -green;");
            
        }
        else {
            YEAR.setStyle("-fx-border-color: -red;");
        }
    }

    public void setCardPlacementCorrect(Boolean isCorrect) {
        if (isCorrect == null) {
            currentCard.resetBorderColor();
        }
        else if (isCorrect == true) {
            currentCard.setBorderColor("-green");
        }
        else {
            currentCard.setBorderColor("-red");
        }
    }

    /**
     * Starts confirmation of player input.
     * Artist and Title Label get colored green if correct and red if incorrect.
     * Sets border color of currentCard green if correct and red if incorrect.
     * Moves to this.checkForWin() after timer finished.
     */
    public void confirmInput() {
        Platform.runLater(() -> {
            // 1) Show front of currentCard and disable dragging stealCard
            if (currentCard != null)
                currentCard.showFront();

            if (stealCard != null)
                stealCard.setDraggable(false);

            // 2) Color border of artist and title input green if correct and red if incorrect
            String artistInput = ARTIST.getText().trim().isEmpty() ? "X" : ARTIST.getText().trim();
            String titleInput = TITLE.getText().trim().isEmpty() ? "X" : TITLE.getText().trim();
            int yearInput = YEAR.isManaged() && !YEAR.getText().isEmpty() ? Integer.parseInt(YEAR.getText().trim()) : -1;

            GAME.sendObject("CHAT:PLAYER_GUESS:" + artistInput + ":" + titleInput);
            addPlayerMessage(GAME.getLocalPlayer(), "ARTIST: \"" + artistInput + "\"\nTITLE: \"" + titleInput + "\"");

            // 3) Send inputs to game logic
            boolean isGuessCorrect = GAME.confirmInput(songCardsToSongs(STRIP.getSongCards()), STRIP.getCardColors(), artistInput, titleInput, yearInput);
            
            // 4) Wait 3 seconds and continue
            if (timerUnit != null) timerUnit.stop();

            timerUnit = new Timer(3);
            timerUnit.start(
                () -> Platform.runLater(() -> 
                    setRemainingTime(timerUnit.getRemainingSeconds())
                ),
                () -> checkForWin(isGuessCorrect)
            );
        });
    }

    /**
     * If guess was correct, check for win.
     * If guess was incorrect, move card to discard pile.
     * After checking, continues game with next player.
     * @param isGuessCorrect Boolean if position of guess was correct.
     */
    private void checkForWin(boolean isGuessCorrect) {
        // 1) Reset styles
        setArtistInputCorrect(null);
        setTitleInputCorrect(null);
        setYearInputCorrect(null);
        setCardPlacementCorrect(null);

        if (stealCard != null) {
            stealCard.resetBorderColor();
            stealCard.setVisible(false);
        }

        // 2) Check for win if guess was correct; keep or discard
        if (isGuessCorrect) {
            GAME.checkForWin(songCardsToSongs(STRIP.getSongCards()));
        }
        else {
            Platform.runLater(() -> {
                final SongCard wrongCard = currentCard; 
            
                if (wrongCard == null) return;

                double sceneX = wrongCard.localToScene(0, 0).getX();
                double sceneY = wrongCard.localToScene(0, 0).getY();
                
                Point2D localPos = sceneToLocal(sceneX, sceneY);

                STRIP.removeCard(wrongCard, false); 

                if (wrongCard.getParent() != this) {
                    getChildren().add(wrongCard);
                }

                wrongCard.setLayoutX(localPos.getX());
                wrongCard.setLayoutY(localPos.getY());
                wrongCard.setTranslateX(0);
                wrongCard.setTranslateY(0);
                wrongCard.toFront();

                Platform.runLater(() -> {
                    DISCARD_PILE.discardCard(wrongCard);
                });
            });

            GAME.handleCardMove(songCardsToSongs(STRIP.getCards()), STRIP.getCardColors());
            GAME.sendObject("OPPONENT:DISCARD");
        }

        // 3) Swap active player
        GAME.finishTurn();
        initializeNewTimer();
    }

    public void showWinnerPane(Player winner) {
        Platform.runLater(() -> {
            // If winner == null -> draw
            if (winner == null || winner.username == null) {
                WinnerPane.drawDialog(this);
                return;
            }

            WinnerPane.winnerDialog(this, winner);
        });
    }

    public void showSongNotAvailableDialog() {
        setInputsEnabled(false);

        Platform.runLater(() -> {
            boolean skip = StyleDialog.questionDialog(
                "Song Not Available",
                "Seems like this song isn't available in your region!\nWould you like to skip and receive another song?",
                "Skip"
            );

            if (skip) GAME.skipSong(false);
        });

        setInputsEnabled(true);
    }

    // #endregion

    //#region MULTIPLAYER OPERATIONS

    // ==============================
    // Opponent Pane Operations
    // ==============================

    /**
     * Initializes OpponentPane with oponnent Card Strip, Avatar and Username.
     * @param opponent Player object of opponent.
     */
    public void initializeOpponentPane(Player opponent) {
        PLAYER_PANE.initialize(opponent, GAME.getGameOptions().cardAmount, GAME.getGameOptions().chipAmount);
        PLAYER_PANE.setVisible(true);
        PLAYER_PANE.setManaged(true);
        PLAYER_PANE.updateChipDisplay(CONTROLS_HEIGHT, CONTROLS_HEIGHT);
        PLAYER_PANE.updateChipDisplay(opponent.hitmasterPoints, GAME.getGameOptions().chipAmount);
    }

    /**
     * Swaps current player's Card Strip with opponent.
     */
    public void switchSideWithOpponent() {
        if (!GAME.isMultiplayer())
            return;

        Platform.runLater(() -> {
            // 1) Clear area of current player
            GAME.getPreviousPlayer().colorIdxs = STRIP.getCardColors();
            STRIP.clear();
            removeAllHitmasterChips();

            // 2) Set new player progress for current player
            for (Song song : GAME.getCurrentPlayer().songs) {
                SongCard card = new SongCard(this, song);
                card.showFront();
                STRIP.addCard(card);
            }

            for (int i = 0; i < GAME.getCurrentPlayer().hitmasterPoints; i++) {
                this.addHitmasterChip();
            }

            // 3) Set new opponent progress
            PLAYER_PANE.updateAvatar(GAME.getPreviousPlayer());
            PLAYER_PANE.setName(GAME.getPreviousPlayer().username);
            PLAYER_PANE.setSongs(GAME.getPreviousPlayer().songs, GAME.getPreviousPlayer().colorIdxs);
            PLAYER_PANE.updateChipDisplay(GAME.getPreviousPlayer().hitmasterPoints, GAME.getGameOptions().chipAmount);
        });
    }

    private void inputTyped() {
        String artist = !ARTIST.getText().isBlank() ? ARTIST.getText() : "/";
        String title = !TITLE.getText().isBlank() ? TITLE.getText() : "/";
        String year = !YEAR.getText().isBlank() ? YEAR.getText() : "/";

        GAME.sendObject("INPUT:" + artist + ":" + title + ":" + year);
    }

    public void inputReceived(String artist, String title, String year) {
        PLAYER_PANE.setBubbleText(artist, title, year);
    }

    /**
     * Replaces cards in Opponent Pane with a new set of songs.
     * @param songs New set of songs for Opponent Pane.
     */
    public void updateOpponentCards(List<Song> songs, List<Integer> colorIdxs) {
        Platform.runLater(() -> PLAYER_PANE.setSongs(songs, colorIdxs));
    }

    /**
     * Adds a card at the end of list of cards in Opponent Pane.
     * Called when initializing Opponent Pane with starting card.
     * @param song
     */
    public void addOpponentCard(Song song, int colorIdx) {
        Platform.runLater(() -> PLAYER_PANE.addSong(song, colorIdx));
    }

    /**
     * Adds a chip to Opponent Pane.
     * Only works when opponent has less than three chips.
     */
    public void addOpponentChip() {
        Platform.runLater(() -> PLAYER_PANE.addChip());
    }

    public void addOpponentChips(int toAdd) {
        for (int i = 0; i < toAdd; i++) {
            Platform.runLater(() -> PLAYER_PANE.addChip());
        }
    }

    public void removeOpponentChips(int toRemove) {
        for (int i = toRemove; i > 0; i--) {
            Platform.runLater(() -> PLAYER_PANE.removeChip());
        }
    }

    /**
     * Removes a chip from Opponent Pane.
     * Only works when opponent has one or more chips.
     */
    public void removeOpponentChip() {
        Platform.runLater(() -> PLAYER_PANE.removeChip());
    }

    /**
     * Removes all chips from Opponent Pane.
     * If opponent has no chips, method will do nothing.
     */
    public void removeAllOpponentChips() {
        while (PLAYER_PANE.getChipsCount() > 0) {
            Platform.runLater(() -> PLAYER_PANE.removeChip());
        }
    }

    /**
     * Paints a card's border in Opponent Pane in a given color.
     * @param song Song of card to color in Opponent Pane.
     * @param cssColor New color of card's border as CSS value.
     */
    public void paintOpponentCard(Song song, String cssColor) {
        Platform.runLater(() -> {
            PLAYER_PANE.paintPlayerCard(song, cssColor);
        });
    }

    /**
     * Resets all card borders in Opponent Pane.
     * Default color of card borders is black.
     */
    public void resetOpponentCard() {
        Platform.runLater(() -> {
            PLAYER_PANE.resetPlayerCard();
        });
    }

    // ==============================
    // Steal Operations
    // ==============================

    /**
     * Shows overlay with countdown and button to attempt a steal.
     */
    public void showStealOverlay() {
        Platform.runLater(() -> {
            StealOverlayPane overlay = new StealOverlayPane(this, 5);

            getChildren().add(overlay);

            overlay.resize(getWidth(), getHeight());
            overlay.relocate(0, 0);
            overlay.toFront();

            setTimerForOpponent(GAME.getGameOptions().stealTime);
        });
    }

    /**
     * Sends object that player doesn't attempt a steal to opponent player.
     * Called when timer of StealOverlayPane runs out.
     */
    public void stealSkip() {
        GAME.sendObject("OPPONENT_STEAL_SKIP");
    }

    /**
     * Runs startStealAction() method in Game class.
     * Called when button in StealOverlayPane gets pressed.
     */
    public void stealButtonPressed() {
        GAME.startStealAction();
    }

    /**
     * Starts the countdown for the second player to steal the SongCard by guessing it correct.
     * If no player interrupts game continues with reveal.
     */
    private void startStealTime() {
        // 1) Lock current guess by disabling all inputs
        this.setInputsEnabled(false);
        currentCard.setDraggable(false);

        // 2) Skip if multiplayer is disabled or opponent doesn't have any chips
        if (!GAME.isMultiplayer() || GAME.getPreviousPlayer().hitmasterPoints < 1) {
            this.confirmInput();
            return;
        }

        // 3) Set Status
        CHAT.addInfoMessage(GAME.getCurrentPlayer().username + " placed their guess - Other players can now attempt to steal!");

        // 4) Enable steal action
        if (GAME.isLAN()) {
            GAME.startStealTimer();
            currentCard.startCountdown(5);
        }
        else {
            currentCard.setStealState(true);

            // 5) Start Timer
            if (timerUnit != null)
                timerUnit.stop();
            
            timerUnit = new Timer(3);
            timerUnit.start(
                () -> Platform.runLater(() -> 
                    setRemainingTime(timerUnit.getRemainingSeconds())
                ),
                () -> Platform.runLater(() -> {
                    currentCard.setStealState(false);

                    if (!isStealing)
                        this.confirmInput();
                })
            );
        }
    }

    /**
     * Starts a new stealing action by the opponent player.
     * Opponent gets to pick a different position than current player.
     * If opponent's guess was right, they get the SongCard instead of current player.
     * Called when button "Steal?" gets pressed.
     */
    public void startStealAction() {
        // 1) Skip if opponent doesn't have enough chips or game isn't multiplayer
        if (GAME.getPreviousPlayer().hitmasterPoints < 1 || !GAME.isMultiplayer())
            return;

        GAME.getPreviousPlayer().hitmasterPoints--;
        PLAYER_PANE.removeChip();

        // 2) Set steal state
        isStealing = true;
        CHAT.addInfoMessage(GAME.getPreviousPlayer().username + " is attempting to steal!");

        timerUnit.stop();
        currentCard.setStealState(false);
        
        // 3) Add new Card to steal
        stealCard = new PlayerCard(GAME.getPreviousPlayer());
        stealCard.setVisible(true);
        stealCard.setLayoutX(500); 
        stealCard.setLayoutY(50);
        stealCard.toFront();

        STRIP.registerExternalCard(stealCard);
        OVERLAY.getChildren().add(stealCard);
        setInputsEnabled(true);

        // 4) Set timer (Load steal duration from Game Options)
        timerUnit = new Timer(GAME.getGameOptions().stealTime);
        timerUnit.start(
            () -> Platform.runLater(() ->
                setRemainingTime(timerUnit.getRemainingSeconds())
            ),
            () -> Platform.runLater(() -> {
                if (stealCard != null) {
                    stealCard.setVisible(true);
                    this.getChildren().remove(stealCard);

                    isStealing = false;
                    currentCard.setStealState(false);
                    this.confirmInput();
                }
            })
        );
    }

    /**
     * Check if opponent's steal attempt was successful.
     * Returns if opponent card doesn't have a valid steal position.
     */
    private void checkStealGuess() {
        // 1) Check valid input position
        if (!this.checkValidStealPosition())
            return;

        isStealing = false;
        timerUnit.stop();

        // 2) Check position of steal card
        boolean guess = GAME.checkStealOrder(STRIP.getCards());
        if (guess && !GAME.checkSongOrder(songCardsToSongs(STRIP.getSongCards()))) {
            stealCard.setBorderColor("rgb(0, 255, 0)");
            GAME.addSongToPlayer(GAME.getPreviousPlayer());
        }
        else {
            stealCard.setBorderColor("rgb(255, 0, 0)");
        }

        // 3) Reveal guesses
        this.confirmInput(); 
    }

    /**
     * Checks if stealCard has a valid position.
     * stealCard is not allowed to be directly next to currentCard.
     * @return Validation result.
     */
    private boolean checkValidStealPosition() {
        // 1) Get list of song cards
        List<Card> cards = STRIP.getCards();

        // 2) Look for currentCard index
        int currentCardIdx = -1;
        for (int i = 0; i < cards.size(); i++) {
            if (cards.get(i).equals(currentCard)) {
                currentCardIdx = i;
                break;
            }
        }

        // 3) Loook for stealCard index
        int stealCardIdx = -1;
        for (int i = 0; i < cards.size(); i++) {
            if (cards.get(i).equals(stealCard)) {
                stealCardIdx = i;
                break;
            }
        }

        // 4) Return if position is valid
        if (currentCardIdx == -1 || stealCardIdx == -1)
            return false;

        return (!(stealCardIdx - 1 == currentCardIdx) && !(stealCardIdx + 1 == currentCardIdx));
    }

    // ==============================
    // Get Operations
    // ==============================

    /**
     * Gets Opponent Pane and returns it.
     * @return Opponent Pane.
     */
    public PlayerPane getOpponentPane() {
        return this.PLAYER_PANE;
    }

    //#endregion

    private Region getVerticalSpacer() {
        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    public void setPing(int ping) {
        PING.setPing(ping);
    }

    public void setPingDisconnected() {
        PING.setDisconnected();
    }

    public GameLogic getGameLogic() {
        return GAME;
    }

    private Region getHorizontalSpacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    private void openExitDialog() {
        boolean exit = StyleDialog.questionDialog("Confirm Exit",
            "Are you sure you want to exit the game?",
            "Exit"
        );

        if (exit) {
            GAME.sendObject("EXIT");
            GAME.stopAllTasks();
            Navigation.getInstance().toMainMenu();
        }
    }

    private List<Song> songCardsToSongs(List<? extends Card> cards) {
        List<Song> songs = new LinkedList<>();

        for (Card card : cards) {
            if (card instanceof SongCard songCard) {
                songs.add(songCard.song);
            }
            else {
                songs.add(new Song());
            }
        }

        return songs;
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();

        OVERLAY.resizeRelocate(
            0,
            0,
            getWidth(),
            getHeight()
        );

        OVERLAY.toFront();
    }
}
