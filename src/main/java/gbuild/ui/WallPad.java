package gbuild.ui;

import gbuild.move.Direction;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;

/**
 * One of the two wall pads, as in Build Tools' poster mover. The square pad has the four diagonal arrows: each moves
 * the square the item hangs from (w=) along one room axis. The pixel pad has up, right, down and left (l=). The centre
 * button cycles the step 1/3/9.
 */
public class WallPad extends GridPane {

    /** What one click asks for: square (dx, dy) and pixels (dox, doy), already multiplied by the step. */
    public interface Move { void to(int dx, int dy, int dox, int doy); }

    private final boolean square;
    private final Move move;
    private int step = 1;

    private final java.util.Map<Direction, Button> keys = new java.util.EnumMap<>(Direction.class);

    public WallPad(boolean square, Move move) {
        this.square = square;
        this.move = move;
        setHgap(4);
        setVgap(4);
        getStyleClass().add("gb-movepad");
        for (Direction d : square
                ? new Direction[]{Direction.UP_LEFT, Direction.UP_RIGHT, Direction.DOWN_LEFT, Direction.DOWN_RIGHT}
                : new Direction[]{Direction.UP, Direction.LEFT, Direction.RIGHT, Direction.DOWN}) {
            Button b = new Button();
            b.setGraphic(Icons.of("arrow", 15, MovePad.degrees(d)));
            b.getStyleClass().add("gb-key");
            b.setTooltip(new Tooltip(tip(d)));
            b.setOnAction(e -> press(d));
            keys.put(d, b);
            add(b, d.col, d.row);
        }
        Button stepBtn = new Button(label());
        stepBtn.getStyleClass().addAll("gb-key", "gb-step");
        stepBtn.setTooltip(new Tooltip(square ? "Passo por clique: 1, 3 ou 9 quadrados" : "Passo por clique: 1, 3 ou 9 pixels"));
        stepBtn.setOnAction(e -> { step = Direction.nextStep(step); stepBtn.setText(label()); });
        add(stepBtn, 1, 1);
    }

    /** True when this pad has the arrow (the NumPad key of that direction belongs to it). */
    public boolean has(Direction d) {
        boolean diagonal = d.dx == 0 || d.dy == 0;
        return square == diagonal;
    }

    /** Clicks the arrow of that direction, if this pad has it. */
    public void press(Direction d) {
        if (!has(d)) return;
        Motion.flash(keys.get(d));
        int s = step;
        if (square) {
            // ↖ x−1, ↗ y−1, ↘ x+1, ↙ y+1: each diagonal follows one line of the floor
            move.to(d.dx * s, d.dy * s, 0, 0);
        } else {
            move.to(0, 0, Integer.signum(d.dx - d.dy) * s, Integer.signum(d.dx + d.dy) * s);
        }
    }

    private String label() { return "×" + step; }

    private String tip(Direction d) {
        String what = !square ? (d == Direction.UP ? "sobe" : d == Direction.DOWN ? "desce" : d == Direction.LEFT ? "esquerda" : "direita")
                : d == Direction.UP_LEFT ? "x − 1" : d == Direction.UP_RIGHT ? "y − 1" : d == Direction.DOWN_RIGHT ? "x + 1" : "y + 1";
        return what + " · NumPad " + d.numpad;
    }
}
