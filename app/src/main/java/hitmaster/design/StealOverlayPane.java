package hitmaster.design;

import hitmaster.views.GameView;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.util.Duration;

public class StealOverlayPane extends StackPane {

    private final Label timerLabel;
    private final Button actionButton;
    private Timeline timeline;
    private int remainingSeconds;
    private Circle progressCircle;
    private final int initialSeconds;
    private final GameView parentContainer;

    /**
     * Creates a dark overlay with timer.
     * @param parentContainer Das Container-Pane der GameView (z.B. die View selbst), aus dem sich das Overlay später wieder entfernt.
     * @param initialSeconds Die Startzeit für den Timer in Sekunden.
     */
    public StealOverlayPane(GameView parentContainer, int initialSeconds) {
        this.parentContainer = parentContainer;
        this.initialSeconds = initialSeconds;
        this.remainingSeconds = initialSeconds;

        // 1) Darken background
        setStyle("-fx-background-color: rgba(0, 0, 0, 0.5);");

        setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        setFocusTraversable(true); 

        // 2) Create UI elements
        timerLabel = new Label(String.valueOf(remainingSeconds));
        timerLabel.setStyle("-fx-text-fill: #fff");
        timerLabel.setFont(Font.font("System", FontWeight.BOLD, 48));

        actionButton = new Button("Attempt Steal");
        actionButton.getStyleClass().add("primary-button");
        actionButton.setFont(Font.font("System", FontWeight.NORMAL, 18));
        
        actionButton.setOnAction(e -> {
            closeOverlay();
            parentContainer.stealButtonPressed();
        });

        // 3) Bind Enter Key to Button
        setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                actionButton.fire();
                event.consume();
            }
        });

        // 4) Layout
        StackPane timerCircle = createTimerCircle();

        VBox contentBox = new VBox(30, timerCircle, actionButton);
        contentBox.setAlignment(Pos.CENTER);
        getChildren().add(contentBox);

        // 5) Timer
        startTimer();

        Platform.runLater(this::requestFocus);
    }

    private void startTimer() {
        timeline = new Timeline(new KeyFrame(Duration.seconds(1), event -> {

            remainingSeconds--;

            timerLabel.setText(String.valueOf(remainingSeconds));

            double progress = Math.max(0,
                (double) remainingSeconds / initialSeconds);

            double circumference = 2 * Math.PI * 55;

            progressCircle.setStrokeDashOffset(
                circumference * (1 - progress)
            );

            if (remainingSeconds <= 0) {
                closeOverlay();
                parentContainer.stealSkip();
            }
        }));

        timeline.setCycleCount(initialSeconds);
        timeline.play();
    }

    private StackPane createTimerCircle() {
        Circle backgroundCircle = new Circle(55);
        backgroundCircle.setFill(Color.TRANSPARENT);
        backgroundCircle.setStroke(Color.rgb(255, 255, 255, 0.2));
        backgroundCircle.setStrokeWidth(8);

        progressCircle = new Circle(55);
        progressCircle.setFill(Color.TRANSPARENT);
        progressCircle.setStroke(Color.CYAN);
        progressCircle.setStrokeWidth(8);
        progressCircle.setStrokeLineCap(StrokeLineCap.BUTT);

        double circumference = 2 * Math.PI * 55;

        progressCircle.getStrokeDashArray().setAll(
            circumference
        );

        progressCircle.setStrokeDashOffset(0);
        progressCircle.setRotate(-90);

        StackPane circlePane = new StackPane(
            backgroundCircle,
            progressCircle,
            timerLabel
        );

        circlePane.setMinSize(120, 120);
        circlePane.setPrefSize(120, 120);
        circlePane.setMaxSize(120, 120);

        return circlePane;
    }

    public void closeOverlay() {
        if (timeline != null) {
            timeline.stop();
        }

        if (parentContainer != null) {
            parentContainer.getChildren().remove(this);
        }
    }
}