package gbuild.move;

/**
 * The 8 arrows of the move pad, laid out as they look on screen in Habbo's isometric view.
 * Room x grows towards the bottom-right of the screen, room y towards the bottom-left.
 */
public enum Direction {
    UP_LEFT("↖", -1, 0, 0, 0, 7),
    UP("↑", -1, -1, 0, 1, 8),
    UP_RIGHT("↗", 0, -1, 0, 2, 9),
    LEFT("←", -1, 1, 1, 0, 4),
    RIGHT("→", 1, -1, 1, 2, 6),
    DOWN_LEFT("↙", 0, 1, 2, 0, 1),
    DOWN("↓", 1, 1, 2, 1, 2),
    DOWN_RIGHT("↘", 1, 0, 2, 2, 3);

    public final String arrow;
    public final int dx, dy;
    /** Cell in the 3x3 pad; the center (1,1) is the step button. */
    public final int row, col;
    public final int numpad;

    Direction(String arrow, int dx, int dy, int row, int col, int numpad) {
        this.arrow = arrow; this.dx = dx; this.dy = dy; this.row = row; this.col = col; this.numpad = numpad;
    }

    public static Direction fromNumpad(int key) {
        for (Direction d : values()) if (d.numpad == key) return d;
        return null;
    }

    /** Steps per click: 1 -> 3 -> 9 -> 1. */
    public static int nextStep(int step) {
        return step == 1 ? 3 : step == 3 ? 9 : 1;
    }

    public String describe(int step) {
        StringBuilder sb = new StringBuilder(arrow).append("  ");
        if (dx != 0) sb.append("x").append(dx > 0 ? "+" : "-").append(step).append(' ');
        if (dy != 0) sb.append("y").append(dy > 0 ? "+" : "-").append(step);
        return sb.toString().trim();
    }
}
