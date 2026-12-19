package gbuild.ui;

import gbuild.move.Direction;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;

import java.util.function.BiConsumer;

/** 3x3 arrow pad (line icons) laid out like the isometric room on screen; the center button cycles the step 1/3/9. */
public class MovePad extends GridPane {

    private int step = 1;
    private final Button stepBtn = new Button();

    public MovePad(BiConsumer<Direction, Integer> onMove) {
        setHgap(4);
        setVgap(4);
        getStyleClass().add("gb-movepad");
        for (Direction d : Direction.values()) {
            Button b = new Button();
            b.setGraphic(Icons.of("arrow", 18, degrees(d)));
            b.getStyleClass().add("gb-key");
            b.setTooltip(new Tooltip(tip(d)));
            b.setOnAction(e -> onMove.accept(d, step));
            add(b, d.col, d.row);
        }
        stepBtn.setText(label());
        stepBtn.getStyleClass().addAll("gb-key", "gb-step");
        stepBtn.setTooltip(new Tooltip("Passo por clique: 1, 3 ou 9 quadrados"));
        stepBtn.setOnAction(e -> { step = Direction.nextStep(step); stepBtn.setText(label()); });
        add(stepBtn, 1, 1);
    }

    public int step() { return step; }

    /** Next distance: ×1 → ×3 → ×9 → ×1 (the center key, or its shortcut). */
    public void cycleStep() { step = Direction.nextStep(step); stepBtn.setText(label()); }

    private String label() { return "×" + step; }

    private static String tip(Direction d) { return "NumPad " + d.numpad; }

    /** The arrow icon points up; each direction turns it to where it points on screen. */
    static double degrees(Direction d) {
        return switch (d) {
            case UP -> 0; case UP_RIGHT -> 45; case RIGHT -> 90; case DOWN_RIGHT -> 135;
            case DOWN -> 180; case DOWN_LEFT -> 225; case LEFT -> 270; case UP_LEFT -> 315;
        };
    }
}
