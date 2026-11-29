package hitmaster.design;

import java.util.ArrayList;
import java.util.List;

import hitmaster.GameLogic;
import hitmaster.models.Song;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.util.Duration;

public class CardStripPane extends Pane {
    
    private final GameLogic GAME;
    private final Pane cardOverlay;
    private final List<Card> cards = new ArrayList<>();
    private int originalIndex = -1;
    private int insertIndex = -1;

    private final double BASE_CARDWIDTH = 150;
    private final double CARDHEIGHT = 150;
    private final double BASE_HGAP = 20;

    private final ScrollPane scrollPane = new ScrollPane();
    private final Pane contentPane = new Pane();

    private final Line marker = new Line();


    public CardStripPane(GameLogic game, Pane cardOverlay) {
        this.GAME = game;
        this.cardOverlay = cardOverlay;

        scrollPane.setContent(contentPane);
        scrollPane.setFitToWidth(false);
        scrollPane.setFitToHeight(false);

        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);

        scrollPane.setPannable(true);
        scrollPane.setPadding(Insets.EMPTY);

        scrollPane.setMinViewportHeight(0);
        scrollPane.setMinViewportWidth(0);

        scrollPane.prefWidthProperty().bind(widthProperty());
        scrollPane.prefHeightProperty().bind(heightProperty());

        scrollPane.viewportBoundsProperty().addListener(
            (obs, oldBounds, newBounds) -> layoutCards()
        );

        getChildren().add(scrollPane);

        marker.setStroke(Color.WHITE);
        marker.setStrokeWidth(5);
        marker.getStrokeDashArray().addAll(6.0, 4.0);
        marker.setVisible(false);

        contentPane.getChildren().add(marker);

        getStyleClass().add("card-strip");

        widthProperty().addListener((obs, oldVal, newVal) -> layoutCards());
        heightProperty().addListener((obs, oldVal, newVal) -> layoutCards());
    }

    public void addCard(Card card) {
        if (card == null) return;

        if (!cards.contains(card)) cards.add(card);
        
        layoutCards();
    }
    
    public void registerExternalCard(Card card) {
        card.setOnDragStarted(() -> {
            if (card.getParent() == cardOverlay) return;

            insertIndex = -1;
            marker.setVisible(false);

            originalIndex = cards.indexOf(card);

            if (originalIndex >= 0) {
                cards.remove(originalIndex);
            }

            Point2D scenePoint = card.localToScene(0, 0);

            if (card.getParent() instanceof Pane parent) {
                parent.getChildren().remove(card);
            }

            Point2D overlayPoint = cardOverlay.sceneToLocal(scenePoint);

            cardOverlay.getChildren().add(card);

            card.setLayoutX(overlayPoint.getX());
            card.setLayoutY(overlayPoint.getY());

            layoutCards();
        });

        card.setOnDragged((sceneX, sceneY) -> {
            Point2D stripPoint = CardStripPane.this.sceneToLocal(sceneX, sceneY);

            boolean inside =
                    stripPoint.getX() >= 0
                    && stripPoint.getX() <= getWidth()
                    && stripPoint.getY() >= 0
                    && stripPoint.getY() <= getHeight();

            if (!inside || cards.isEmpty()) {
                insertIndex = -1;
                marker.setVisible(false);
                return;
            }

            Point2D contentPoint = contentPane.sceneToLocal(sceneX, sceneY);

            insertIndex = calculateInsertionIndex(contentPoint.getX());

            updateMarkerPosition(insertIndex);
        });

        card.setOnDragFinished(() -> {
            marker.setVisible(false);

            if (insertIndex >= 0) {
                if (card.getParent() instanceof Pane parent) {
                    parent.getChildren().remove(card);
                }

                int safeIndex = Math.max(0, Math.min(insertIndex, cards.size()));

                cards.add(safeIndex, card);
                contentPane.getChildren().add(card);
            }

            insertIndex = -1;
            originalIndex = -1;

            layoutCards();

            GAME.handleCardMove(getSongs(), getCardColors());
        });
    }


    public void removeCard(SongCard card, boolean removeFromParent) {
        if (card == null) return;

        cards.remove(card);

        contentPane.getChildren().remove(card);
        
        if (removeFromParent && getParent() != null && getParent() instanceof Pane) {
            ((Pane) getParent()).getChildren().remove(card);
        }

        originalIndex = -1;
        insertIndex = -1;
        marker.setVisible(false);

        requestLayout(); 
        layoutCards();
    }

    private int calculateInsertionIndex(double localX) {
        for (int i = 0; i < cards.size(); i++) {
            var bounds = cards.get(i).getBoundsInParent();

            double centerX = (bounds.getMinX() + bounds.getMaxX()) / 2.0;

            if (localX < centerX) {
                return i;
            }
        }

        return cards.size();
    }

    /**
     * Adds a card automatically at the index where it fits according to song.year
     * and animates it moving to that indexed position.
     */
    public void addCardSorted(Card card, int year) {
        if (card == null) return;
        
        // 1) Calculate index
        int targetIndex = 0;
        int newCardYear = year;

        for (int i = 0; i < cards.size(); i++) {
            if (cards.get(i) instanceof SongCard songCard) {
                if (newCardYear >= songCard.song.year) {
                    targetIndex = i + 1;
                }
                else {
                    break;
                }
            }
        }

        // 2) Calculate coordinates
        double initialSceneX = card.localToScene(0, 0).getX();
        double initialSceneY = card.localToScene(0, 0).getY();

        if (card.getParent() != null && card.getParent() != this) {
            ((Pane) card.getParent()).getChildren().remove(card);
        }

        if (!cards.contains(card)) {
            cards.add(targetIndex, card);
        }
        
        layoutCards();

        // 3) Animate movement to CardStripPane
        animateCardToPosition(card, initialSceneX, initialSceneY);
    }

    /**
     * Moves a card into CardStripPane smoothly.
     */
    private void animateCardToPosition(Card card, double fromSceneX, double fromSceneY) {
        double targetX = card.getLayoutX();
        double targetY = card.getLayoutY();

        Point2D localStart = sceneToLocal(fromSceneX, fromSceneY);

        card.setTranslateX(localStart.getX() - targetX);
        card.setTranslateY(localStart.getY() - targetY);

        TranslateTransition transition = new TranslateTransition(Duration.millis(500), card);
        transition.setToX(0);
        transition.setToY(0);
        transition.play();
    }

    private void updateMarkerPosition(int index) {
        if (cards.isEmpty()) {
            marker.setVisible(false);
            return;
        }

        index = Math.max(0, Math.min(index, cards.size()));

        double markerX;

        if (index == 0) {
            var bounds = cards.get(0).getBoundsInParent();

            markerX = bounds.getMinX() - BASE_HGAP / 2.0;

        } else if (index == cards.size()) {
            var bounds = cards.get(cards.size() - 1).getBoundsInParent();

            markerX = bounds.getMaxX() + BASE_HGAP / 2.0;

        } else {
            var leftBounds = cards.get(index - 1).getBoundsInParent();
            var rightBounds = cards.get(index).getBoundsInParent();

            markerX = (leftBounds.getMaxX() + rightBounds.getMinX()) / 2.0;
        }

        var cardBounds = cards.get(0).getBoundsInParent();

        marker.setStartX(markerX);
        marker.setEndX(markerX);

        marker.setStartY(cardBounds.getMinY());
        marker.setEndY(cardBounds.getMaxY());

        marker.toFront();
        marker.setVisible(true);
    }

    private void layoutCards() {
        int totalCards = cards.size();

        double neededWidth =
            totalCards * BASE_CARDWIDTH
            + Math.max(0, totalCards - 1) * BASE_HGAP;

        double viewportWidth = scrollPane.getViewportBounds().getWidth();
        double viewportHeight = scrollPane.getViewportBounds().getHeight();

        if (viewportWidth <= 0) viewportWidth = getWidth();
        if (viewportHeight <= 0) viewportHeight = getHeight();

        double contentWidth = Math.max(viewportWidth, neededWidth);
        double contentHeight = viewportHeight;

        contentPane.setMinSize(contentWidth, contentHeight);
        contentPane.setPrefSize(contentWidth, contentHeight);

        if (totalCards == 0) {
            marker.setVisible(false);
            return;
        }

        double startX = (contentWidth - neededWidth) / 2.0;
        double startY = (contentHeight - CARDHEIGHT) / 2.0;

        for (int i = 0; i < totalCards; i++) {
            Card card = cards.get(i);

            if (card.getParent() == null) {
                contentPane.getChildren().add(card);
            }

            if (card.getParent() != contentPane) continue;

            card.resize(BASE_CARDWIDTH, CARDHEIGHT);

            double x = startX + i * (BASE_CARDWIDTH + BASE_HGAP);

            card.relocate(x, startY);
        }

        marker.toFront();
    }

    public void clear() {
        contentPane.getChildren().removeAll(cards);
        
        cards.clear();
        
        originalIndex = -1;
        insertIndex = -1;
        
        marker.setVisible(false);

        requestLayout();
    }

    public List<Card> getCards() {
        return cards;
    }

    public List<SongCard> getSongCards() {
        List<SongCard> songCards = new ArrayList<>();

        for (Card card : cards) {
            if (card instanceof SongCard songCard)
                songCards.add(songCard);
        }

        return songCards;
    }

    public List<Song> getSongs() {
        List<Song> songs = new ArrayList<>();

        for (Card card : cards) {
            if (card instanceof SongCard songCard && songCard.isShowingFront) {
                songs.add(songCard.song);
            }
            else {
                songs.add(new Song());
            }
        }

        return songs;
    }

    public List<Integer> getCardColors() {
        List<Integer> cardColors = new ArrayList<>();

        for (Card card : cards) {
            if (card instanceof SongCard songCard) {
                cardColors.add(songCard.color.getIdx());
            }
            else {
                cardColors.add(-1);
            }
        }

        return cardColors;
    }
}
