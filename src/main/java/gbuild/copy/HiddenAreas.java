package gbuild.copy;

import gbuild.room.RoomModel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Squares hidden by area hiders ("Ocultador de Área", conf_area_hide), so a preset or copy is never dropped where
 * its furni would vanish. Pure.
 */
public final class HiddenAreas {

    public static final String HIDER_CLASS = "conf_area_hide";

    private HiddenAreas() {}

    /** One hider's rectangle: x, y, width, length, whether it is on and whether it hides the outside instead. */
    public record Area(int x, int y, int w, int l, boolean on, boolean invert) {

        /** From the hider's int data: state, root x, root y, width, length, invisibility, wall items, invert. */
        public static Optional<Area> of(List<Integer> v) {
            if (v == null || v.size() < 5) return Optional.empty();
            int w = v.get(3), l = v.get(4);
            if (w <= 0 || l <= 0) return Optional.empty();
            boolean invert = v.size() >= 8 && v.get(7) == 1;
            return Optional.of(new Area(v.get(1), v.get(2), w, l, v.get(0) == 1, invert));
        }

        /** Inside the rectangle counts even when the hider is off (a wired can switch it on); inverted only when on. */
        public boolean hides(int tx, int ty) {
            boolean inside = tx >= x && tx < x + w && ty >= y && ty < y + l;
            return invert ? on && !inside : inside;
        }
    }

    public static boolean hidden(List<Area> areas, int x, int y) {
        for (Area a : areas) if (a.hides(x, y)) return true;
        return false;
    }

    /**
     * Where the importer works near (x, y): {reserved square, drop square}. Neither is hidden, nor is the square right of
     * the drop square (where triggers are dropped).
     */
    public static Optional<int[][]> dropSpots(RoomModel room, Collection<int[]> avoid, int x, int y, List<Area> hidden) {
        Optional<int[]> reserved = FreeSpace.near(room, avoid, x, y, t -> !hidden(hidden, t[0], t[1]));
        if (reserved.isEmpty()) return Optional.empty();
        int[] r = reserved.get();
        List<int[]> more = new ArrayList<>(avoid);
        more.add(r);
        Optional<int[]> spot = FreeSpace.near(room, more, x, y,
                t -> !hidden(hidden, t[0], t[1]) && !hidden(hidden, t[0] + 1, t[1]));
        return spot.map(s -> new int[][]{r, s});
    }

    /**
     * {reserved, spot} in the room's back corner (lowest x + y), away from the ghost ({@code avoid}): the drop spot,
     * the square right of it (where triggers land) and the reserved square all on floor, under no furni (any square a
     * furni covers, by {@code dims}), not hidden, and not by the door. So dropped wireds never join a wired stack in
     * the room nor land where the preset goes. Empty when the room has no such squares.
     */
    public static Optional<int[][]> cornerSpots(RoomModel room, Collection<int[]> avoid,
                                                java.util.function.IntFunction<int[]> dims, List<Area> hidden) {
        java.util.Set<Long> taken = new java.util.HashSet<>();
        for (int[] t : avoid) taken.add(key(t[0], t[1]));
        for (gbuild.room.FloorFurni f : room.floor())
            for (int[] t : gbuild.ghost.Footprint.of(f.x(), f.y(), f.rot(), dims.apply(f.typeId())).tiles())
                taken.add(key(t[0], t[1]));
        int[] door = room.door();
        java.util.function.BiPredicate<Integer, Integer> free = (x, y) -> x >= 0 && y >= 0
                && room.floorLevel(x, y) >= 0 && !taken.contains(key(x, y)) && !hidden(hidden, x, y)
                && (door == null || Math.max(Math.abs(x - door[0]), Math.abs(y - door[1])) > 1);
        int w = room.width(), h = room.height();
        for (int sum = 0; sum <= w + h; sum++)
            for (int x = 0; x <= sum; x++) {
                int y = sum - x;
                if (x >= w || y >= h || !free.test(x, y) || !free.test(x + 1, y)) continue;
                int[] spot = {x, y};
                for (int r = 1; r <= Math.max(w, h); r++)
                    for (int ty = y - r; ty <= y + r; ty++)
                        for (int tx = x - r; tx <= x + r; tx++) {
                            if (Math.max(Math.abs(tx - x), Math.abs(ty - y)) != r) continue;
                            if (ty == y && tx == x + 1) continue;     // the trigger square
                            if (free.test(tx, ty)) return Optional.of(new int[][]{{tx, ty}, spot});
                        }
            }
        return Optional.empty();
    }

    private static long key(int x, int y) { return ((long) x << 32) | (y & 0xffffffffL); }
}
