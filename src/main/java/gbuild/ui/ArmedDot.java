package gbuild.ui;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.layout.Region;
import javafx.util.Duration;

/** The small blue dot beside a selection mode while clicks in the room pick furni; it blinks so it is noticed. */
public final class ArmedDot extends Region {

    private final Timeline blink = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(opacityProperty(), 1)),
            new KeyFrame(Duration.millis(550), new KeyValue(opacityProperty(), 0.25)),
            new KeyFrame(Duration.millis(1100), new KeyValue(opacityProperty(), 1)));

    public ArmedDot() {
        getStyleClass().add("gb-armed-dot");
        blink.setCycleCount(Animation.INDEFINITE);
        setMouseTransparent(true);
        set(false);
    }

    public void set(boolean on) {
        setVisible(on);
        setManaged(on);
        if (on) blink.play(); else { blink.stop(); setOpacity(1); }
    }

    public boolean isOn() { return isVisible(); }
}
