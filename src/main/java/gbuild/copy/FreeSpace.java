package gbuild.copy;

import gbuild.room.RoomModel;

import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/** A free floor square near a spot: for the importer's reserved square and where the copies are dropped. */
public final class FreeSpace {

    private FreeSpace() {}

    /**
     * Nearest walkable tile with no floor furni (on its base tile) and not in {@code avoid}: by Chebyshev distance,
     * then lowest y, then lowest x. Empty when there is none.
     */
    public static Optional<int[]> near(RoomModel room, Collection<int[]> avoid, int x, int y) {
        Set<Long> blocked = new HashSet<>();
        for (int[] t : avoid) blocked.add(key(t[0], t[1]));
        int max = Math.max(room.width(), room.height());
        for (int r = 0; r <= max; r++) {
            for (int ty = y - r; ty <= y + r; ty++) {
                for (int tx = x - r; tx <= x + r; tx++) {
                    if (Math.max(Math.abs(tx - x), Math.abs(ty - y)) != r) continue;
                    if (tx < 0 || ty < 0 || room.floorLevel(tx, ty) < 0) continue;
                    if (blocked.contains(key(tx, ty)) || !room.at(tx, ty).isEmpty()) continue;
                    return Optional.of(new int[]{tx, ty});
                }
            }
        }
        return Optional.empty();
    }

    private static long key(int x, int y) { return ((long) x << 32) | (y & 0xffffffffL); }
}
