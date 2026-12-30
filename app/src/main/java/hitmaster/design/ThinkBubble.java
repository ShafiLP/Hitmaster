package hitmaster.design;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;

/**
 * Eine Gedankenblase, die einen Text anzeigt.
 * Wird unter anderem verwendet, um den aktuell eingegebenen Guess von Spielern anzuzeigen.
 * @see PlayerPane
 */
public final class ThinkBubble extends VBox {
    
    // Box für Text
    private final Label messageLabel;

    /**
     * Konstruktor für die Klasse {@code ThinkBubble}.
     * Erstellt eine neue Gedankenblase, bestehend aus zwei Punkten und einer Hauptblase.
     */
    public ThinkBubble() {
        super(3);
        setAlignment(Pos.CENTER);

        // Thought circles
        Circle smallDot = new Circle(2.5);
        smallDot.setStyle("-fx-fill: -secondary-brush;");

        Circle bigDot = new Circle(4);
        bigDot.setStyle("-fx-fill: -secondary-brush;");

        VBox dots = new VBox(3, smallDot, bigDot);
        dots.setAlignment(Pos.CENTER);

        // Thought bubble
        messageLabel = new Label();
        messageLabel.setWrapText(true);
        messageLabel.setMaxWidth(180);

        messageLabel.setStyle(
            "-fx-background-color: -secondary-brush;" +
            "-fx-text-fill: -tertiary-brush;" +
            "-fx-font-size: 12px;" +
            "-fx-padding: 9 13 9 13;" +
            "-fx-background-radius: 18px;"
        );

        getChildren().addAll(dots, messageLabel);
        clearMessage();
    }

    /**
     * Setzt den Text, der auf der Hauptblase angezeigt wird.
     * Wenn {@code message} null oder leer ist, wird stattdessen {@code clear()} aufgerufen.
     * @param message Neuer Anzeigetext in der Blase.
     */
    public void setMessage(String message) {
        if (message == null || message.isBlank()) {
            clearMessage();
            return;
        }

        Platform.runLater(() -> messageLabel.setText(message));
        setVisible(true);
        setManaged(true);
    }

    /**
     * Holt den aktuellen Text innerhalb der Blase und gibt diesen zurück.
     * @return Angezeigter Text innerhalb der Blase.
     */
    public String getMessage() {
        return messageLabel.getText();
    }

    /**
     * Leert die Nachricht und blendet die Blase aus.
     */
    public void clearMessage() {
        messageLabel.setText("");
        setVisible(false);
        setManaged(false);
    }
}
