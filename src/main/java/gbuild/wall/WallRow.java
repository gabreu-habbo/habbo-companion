package gbuild.wall;

import gbuild.room.WallLocation;

import java.util.*;

/**
 * Parede → Juntar: the chosen wall furni side by side along the wall, left to right as they are on screen, each
 * picture starting where the one before ends (plus a gap), none on top of another.
 *
 * <p>On screen a wall square sits at ((x − y)·32, (x + y)·16) and l= adds plain pixels. Going right along the right
 * wall is x + 1 (32 px right, 16 down); along the left wall it is y − 1 (32 right, 16 up). So the row follows the
 * slope of the wall: half a pixel down (right wall) or up (left wall) for every pixel to the right.
 */
public final class WallRow {

    /** A wall furni and its picture's edges, in pixels from its anchor (left is usually 0 or negative). */
    public record Item(int id, WallLocation loc, int left, int right) {}

    private WallRow() { }

    /** Where each one goes; the leftmost stays put and sets the wall and the height. */
    public static Map<Integer, WallLocation> line(List<Item> items, int gap) {
        Map<Integer, WallLocation> out = new LinkedHashMap<>();
        if (items.isEmpty()) return out;
        List<Item> order = new ArrayList<>(items);
        order.sort(Comparator.comparingInt((Item i) -> screenX(i.loc()) + i.left()).thenComparingInt(Item::id));
        Item first = order.get(0);
        WallLocation base = first.loc();
        out.put(first.id(), base);
        int cursor = screenX(base) + first.right() + gap;
        for (Item i : order.subList(1, order.size())) {
            int anchor = cursor - i.left();
            out.put(i.id(), along(base, anchor - screenX(base)));
            cursor = anchor + i.right() + gap;
        }
        return out;
    }

    /**
     * A picture's left and right edge from its anchor, from its layers ({dx, width} each, size-64 pixels); null when
     * there are none (not loaded yet).
     */
    public static int[] edges(List<double[]> parts) {
        if (parts == null || parts.isEmpty()) return null;
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (double[] p : parts) { lo = Math.min(lo, p[0]); hi = Math.max(hi, p[0] + p[1]); }
        return new int[]{(int) Math.floor(lo), (int) Math.ceil(hi)};
    }

    static int screenX(WallLocation l) { return (l.x() - l.y()) * 32 + l.ox(); }

    /** {@code base} moved {@code d} pixels to the right along its wall. */
    static WallLocation along(WallLocation base, int d) {
        int squares = Math.floorDiv(base.ox() + d, 32) - Math.floorDiv(base.ox(), 32);
        int rest = d - 32 * squares;
        int slope = base.left() ? -1 : 1;
        int oy = base.oy() + Math.floorDiv(slope * rest, 2);
        return base.left()
                ? new WallLocation(base.x(), base.y() - squares, base.ox() + rest, oy, true)
                : new WallLocation(base.x() + squares, base.y(), base.ox() + rest, oy, false);
    }
}
