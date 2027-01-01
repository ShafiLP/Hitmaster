package hitmaster.design;

import java.util.ArrayList;
import java.util.List;

import hitmaster.models.Player;
import hitmaster.models.Song;
import hitmaster.services.Log;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/**
 * Ein einblendbarer Bereich für einen gegnerischen Spieler.
 * Enthält Benutzernamem, Profilbild, Gedankenblase, Chips und Kartenstreifen.
 */
public final class PlayerPane extends VBox {

    // Zugehöriger Spieler zum Pane
    private Player player;

    // UI Elemente
    private StackPane avatarContainer;
    private Label nameLabel;
    private VBox chipDisplay;
    private FlowPane cardRowPane;
    private Label cardCountLabel;

    // Songkarten
    private final List<Song> playerSongs = new ArrayList<>();
    private final List<MiniSongCard> miniSongCards = new ArrayList<>();
    private int maxCards = 10;

    // Gedankenblase
    private ThinkBubble thinkBubble;
    private String artistInput;
    private String titleInput;
    private String yearInput;

    // Chips
    private int currentChips = 0;
    private int maxChips = 0;
    
    // Konstanten
    private final double CARD_SIZE = 100.0; 
    private final double CARD_GAP = 10.0;

    private final double CHIP_SIZE = 9;
    private final double CHIP_GAP = 3;

    // ==============================
    // #region Konstruktor
    // ==============================

    /**
     * Konstruktor für die Klasse {@code PlayerPane}.
     * Ruft den Konstruktor von {@code VBox} mit dem Parameter {@code 10} auf.
     */
    public PlayerPane() {
        super(10);
    }

    /**
     * Initialisiert das {@code PlayerPane}.
     * Setzt den Spieler und erstellt das Layout mit Spielername, Avatar, Gedankenblase, Chips und Kartenstreifen.
     * @param player Spielerobjekt mit Name und Avatar.
     * @param maxChips Maximale Anzahl an Chips, die der Spieler besitzen kann.
     */
    public void initialize(Player player, int maxCards, int maxChips) {
        this.player = player;
        if (player == null) {
            player = new Player("null", "null");
        }

        this.maxCards = maxCards;

        this.maxChips = Math.max(0, Math.min(10, maxChips));
        this.currentChips = player.hitmasterPoints;

        setAlignment(Pos.CENTER_LEFT);
        setPadding(new Insets(10, 20, 10, 20));
        
        setStyle(
            "-fx-background-color: rgba(255, 255, 255, 0.03);" +
            "-fx-border-color: rgba(255, 255, 255, 0.05);" +
            "-fx-border-width: 0 0 1 0;"
        );

        // ===== SPIELERINFORMATION =====
        avatarContainer = new StackPane();
        avatarContainer.setMinSize(60, 60);
        avatarContainer.setPrefSize(60, 60);
        avatarContainer.setMaxSize(60, 60);

        updateAvatar(player);

        thinkBubble = new ThinkBubble();

        nameLabel = new Label(player.username);
        nameLabel.getStyleClass().add("subheader");

        chipDisplay = new VBox(CHIP_GAP);
        chipDisplay.setAlignment(Pos.CENTER);
        updateChipDisplay(player.hitmasterPoints, this.maxChips);

        VBox avatarSection = new VBox(4);
        avatarSection.setAlignment(Pos.CENTER);
        avatarSection.getChildren().addAll(nameLabel, avatarContainer, chipDisplay, thinkBubble);

        HBox profileSection = new HBox(12, avatarSection);
        profileSection.setAlignment(Pos.CENTER_LEFT);

        // ===== KARTENSTREIFEN =====
        cardRowPane = new FlowPane();

        cardRowPane.setHgap(CARD_GAP);
        cardRowPane.setVgap(CARD_GAP);
        cardRowPane.setAlignment(Pos.TOP_LEFT);

        cardRowPane.setMinWidth(0);
        cardRowPane.setMaxWidth(Double.MAX_VALUE);

        cardCountLabel = new Label();
        cardCountLabel.getStyleClass().add("description");
        setCurrentCards();

        VBox cardsBox = new VBox(2, cardCountLabel, cardRowPane);

        // ===== GESAMTLAYOUT =====
        HBox contentPane = new HBox(15, profileSection, cardsBox);
        contentPane.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(cardRowPane, Priority.ALWAYS);

        getChildren().add(contentPane);
    }

    // #endregion

    // ==============================
    // #region Spieler
    // ==============================

    /**
     * Setzt den Benutzernamen für den Spieler.
     * @param newName Neuer Benutzername.
     */
    public void setName(String newName) {
        nameLabel.setText(newName);
    }

    /**
     * Aktualisiert das Profilbild.
     * Wenn das Bild null ist, wird der Benuztzername verwendet,
     * um ein neues Standardbild aus Anfangsbuchstabe und einem farbigen Hintergrund zu erstellen.
     * @param player Spielerobjekt mit dem Avatar.
     */
    public void updateAvatar(Player player) {
        this.player = player;
        avatarContainer.getChildren().clear();

        if (player != null) {
            StackPane playerAvatar = player.getPlayerImage(60);
            avatarContainer.getChildren().add(playerAvatar);
        }
    }

    // #endregion

    // ==============================
    // #region Songs
    // ==============================

    /**
     * Ersetzt alle Songs im Kartenstreifen mit einer neuen Liste an Songs.
     * Wenn zu wenig Farbindizes angegeben werden, wird abgebrochen.
     * @param songs Liste der Songs, die eingesetzt werden sollen.
     * @param colorIdxs Indizes der Farben für jede Karte.
     */
    public void setSongs(List<Song> songs, List<Integer> colorIdxs) {
        // 1) Karten leeren
        playerSongs.clear();

        miniSongCards.clear();
        cardRowPane.getChildren().clear();
        
        // 2) Überprüfe Listen
        if (songs.isEmpty() || colorIdxs.isEmpty()) return;
        if (colorIdxs.size() < songs.size()) return;

        // 3) Füge Songs hinzu
        playerSongs.addAll(songs);
        for (int i = 0; i < songs.size(); i++) {
            MiniSongCard songCard = createMiniCard(songs.get(i), colorIdxs.get(i), CARD_SIZE);
            miniSongCards.add(songCard);
            cardRowPane.getChildren().add(songCard);
        }
        
        // 4) Aktualisiere Count Label
        setCurrentCards();
    }

    /**
     * Fügt einen einzigen Song als Karte zur Liste hinzu.
     * Wird an das Ende der Liste angefügt.
     * @param song Song, der hinzugefügt werden soll.
     * @param colorIdx Index der Kartenfarbe für den Song.
     */
    public void addSong(Song song, int colorIdx) {
        playerSongs.add(song);

        MiniSongCard card = createMiniCard(song, colorIdx, CARD_SIZE);
        miniSongCards.add(card);
        
        cardRowPane.getChildren().add(card);

        setCurrentCards();
    }

    /**
     * Holt alle Songs in der Liste und gibt sie zurück.
     * @return Alle Songs die dem Spieler dieses Panes zugewiesen sind.
     */
    public List<Song> getSongs() {
        return playerSongs;
    }

    /**
     * Färbt den Rand einer Karte.
     * @param song Song, dessen Rand der Karte gefärbt werden soll.
     * @param cssColor Farbe des Randes, kompatibel mit CSS.
     */
    public void paintPlayerCard(Song song, String cssColor) {
        // 1) Search for song
        for (int i = 0; i < miniSongCards.size(); i++) {
            if (miniSongCards.get(i).getSong().id == song.id) {
                // 2) Paint border of card
                miniSongCards.get(i).paintBorder(cssColor);
                return;
            }
        }

        Log.Error("Couldn't find song with ID " + song.id + " in Player Pane. Couldn't paint border.");
    }

    /**
     * Fäbrt den Rand aller Karten zurück zu schwarz.
     */
    public void resetPlayerCard() {
        for (int i = 0; i < miniSongCards.size(); i++) {
            miniSongCards.get(i).paintBorder("black");
        }
    }

    /**
     * Erstellt eine kleine Songkarte für einen Song.
     * @param song Song für die Karte.
     * @param colorIdx Index für die Farbe der Karte.
     * @param size Größe der Karte.
     */
    private MiniSongCard createMiniCard(Song song, int colorIdx, double size) {
        if (player == null) {
            return new MiniSongCard(song, colorIdx, size, null, Color.GRAY, "?");
        }
        
        return new MiniSongCard(
            song, colorIdx, size, 
            player.img, 
            player.color != null ? player.color : Color.GRAY, 
            player.initial != null ? player.initial : "?"
        );
    }

    /**
     * Aktualisiert das Label für die Aktuelle Anzahl an Karten,
     * die der Spieler besitzt.
     */
    private void setCurrentCards() {
        int currentCards = player.songs.size();
        cardCountLabel.setText(currentCards + " / " + maxCards);
    }

    // #endregion

    // ==============================
    // #region Chips
    // ==============================

    /**
     * Ändert die Anzahl der gefüllten und nicht gefüllten Chips im Pane.
     * Wenn {@code maxChips} 5 oder mehr beträgt, werden zwei Zeilen angelegt.
     * Die Anzahl von {@code currentChips} wird direkt übernommen.
     * @param currentChips Aktuelle Anzahl der Chips, die der Spieler dieses Panes aktuell besitzt.
     * @param maxChips Maximale Anzahl an Chips, die ein Spieler besitzen darf.
     */
    public void updateChipDisplay(int currentChips, int maxChips) {
        chipDisplay.getChildren().clear();
        if (maxChips == 0) return;

        this.currentChips = currentChips;

        HBox topRow = new HBox(CHIP_GAP);
        HBox bottomRow = new HBox(CHIP_GAP);

        topRow.setAlignment(Pos.CENTER);
        bottomRow.setAlignment(Pos.CENTER);

        int topCount = maxChips <= 4 ? maxChips : (maxChips + 1) / 2;
        int bottomCount = maxChips <= 4 ? 0 : maxChips / 2;

        for (int i = 0; i < maxChips; i++) {
            Circle chip = createChip(i < currentChips);

            if (i < topCount) {
                topRow.getChildren().add(chip);
            }
            else {
                bottomRow.getChildren().add(chip);
            }
        }

        chipDisplay.getChildren().add(topRow);

        if (bottomCount > 0) {
            chipDisplay.getChildren().add(bottomRow);
        }
    }

    /**
     * Erstellt einen neuen Mini-Chip für das Pane.
     * Anders als bei {@code ChipPane} wird hier nur eine kleine Variante ohne Text angezeigt.
     * @see ChipPane
     * @param filled Wenn true, wird das innere des Chips gefüllt; sonst nur der Umriss.
     * @return Erstellter Chip.
     */
    private Circle createChip(boolean filled) {
        Circle chip = new Circle(CHIP_SIZE / 2);

        chip.setStyle(
            "-fx-stroke: -primary-brush;" +
            "-fx-stroke-width: 1;" +
            "-fx-fill: " + (filled ? "-secondary-accent-brush" : "transparent")  + ";"
        );

        return chip;
    }

    /**
     * Fügt einen Chip zum Spieler hinzu.
     */
    public void addChip() {
        if (currentChips < maxChips) {
            currentChips ++;
            updateChipDisplay(currentChips, maxChips);
        }
    }

    /**
     * Entfernt einen Chip vom Spieler.
     */
    public void removeChip() {
        if (currentChips > 0) {
            currentChips--;
            updateChipDisplay(currentChips, maxChips);
        }
    }

    /**
     * Holt die Anzahl der Chips und gibt sie zurück.
     * @return Anzahl der Chips des Spielers.
     */
    public int getChipsCount() {
        return currentChips;
    }

    // #endregion

    // ==============================
    // #region Gedankenblase
    // ==============================

    /**
     * Setzt den Text innerhalb der Gedankenblase.
     * @param text Neuer Text in der Blase.
     */
    public void setBubbleText(String text) {
        thinkBubble.setMessage(text);
    }

    /**
     * Setzt den Text innerhalb der Gedankenblase mit Interpret, Titel und Jahr.
     * Wenn einer der Werte {@code null} ist, wird dieser ignoriert.
     * @param artist Interpret für den Text.
     * @param title Songtitel für den Text.
     * @param year Jahr für den Text.
     */
    public void setBubbleText(String artist, String title, String year) {
        // 1) Setzte neue globale Variabeln
        if (!artist.equals(artistInput)) artistInput = artist.replaceAll("/", "");
        if (!title.equals(titleInput)) titleInput = title.replaceAll("/", "");
        if (!year.equals(yearInput)) yearInput = year.replaceAll("/", "");

        // 2) Prüfe ob Eingabe leer ist
        if (artistInput.isBlank() && titleInput.isBlank() && yearInput.isBlank()) {
            thinkBubble.clearMessage();
            return;
        }

        // 3) Generiere den anzuzeigenden String
        String inputText = (titleInput == null || titleInput.isBlank() ? "…" : "\"" + titleInput + "\"");
        
        if (artistInput != null && !artistInput.isBlank()) {
            inputText += " by " + "\"" + artistInput + "\"";
        }

        if (yearInput != null && !yearInput.isBlank()) {
            inputText += " from the year " + yearInput;
        }

        // 4) Zeige den Text an
        setBubbleText(inputText);
    }

    /**
     * Leert den Text innerhalb der Blase und blendet sie aus.
     */
    public void clearBubble() {
        thinkBubble.clearMessage();
    }

    // #endregion
}
