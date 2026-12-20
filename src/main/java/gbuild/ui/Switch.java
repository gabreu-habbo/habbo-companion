package gbuild.ui;

import javafx.geometry.Pos;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/** An on/off switch: a pill track with a knob that sits left (off) or right (on, yellow). */
public final class Switch extends ToggleButton {

    public Switch() { this(false); }

    public Switch(boolean on) {
        Region knob = new Region();
        knob.getStyleClass().add("gb-switch-knob");
        StackPane track = new StackPane(knob);
        track.getStyleClass().add("gb-switch-track");
        StackPane.setAlignment(knob, Pos.CENTER_LEFT);
        knob.setTranslateX(3);
        selectedProperty().addListener((o, a, b) -> Motion.slideX(knob, b ? 19 : 3));
        setGraphic(track);
        getStyleClass().add("gb-switch");
        setSelected(on);
        knob.setTranslateX(on ? 19 : 3);
    }
}
