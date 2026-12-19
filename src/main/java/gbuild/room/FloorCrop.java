package gbuild.room;

import java.util.Set;

/**
 * "Cortar o quarto": the floor code with every square that holds no furni taken out ("x"), except the door and the
 * square in front of it. Empty columns on the right and rows at the bottom are trimmed; the left and top stay, so
 * every square keeps its coordinates and no furni moves.
 */
public final class FloorCrop {

    /** The new code (rows split by "\n") and how many squares it takes out. */
    public record Result(String code, int removed) {}

    private FloorCrop() {}

    public static long key(int x, int y) { return ((long) x << 32) | (y & 0xffffffffL); }

    /** {@code doorDir}: 0 north, 2 east, 4 south, 6 west (others count as the nearest of these). */
    public static Result crop(String code, Set<Long> furni, int doorX, int doorY, int doorDir) {
        String[] rows = code.split("\n");
        int h = rows.length, w = 0;
        for (String r : rows) w = Math.max(w, r.length());
        char[][] g = new char[h][w];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) g[y][x] = x < rows[y].length() ? Character.toLowerCase(rows[y].charAt(x)) : 'x';
        int d = Math.floorMod(Math.round(doorDir / 2f) * 2, 8);
        int fx = doorX + (d == 2 ? 1 : d == 6 ? -1 : 0), fy = doorY + (d == 4 ? 1 : d == 0 ? -1 : 0);
        int removed = 0;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                if (g[y][x] == 'x') continue;
                boolean keep = furni.contains(key(x, y)) || (x == doorX && y == doorY) || (x == fx && y == fy);
                if (!keep) { g[y][x] = 'x'; removed++; }
            }
        int lastY = h - 1, lastX = w - 1;
        while (lastY > 0 && new String(g[lastY]).chars().allMatch(c -> c == 'x')) lastY--;
        outer:
        while (lastX > 0) {
            for (int y = 0; y <= lastY; y++) if (g[y][lastX] != 'x') break outer;
            lastX--;
        }
        StringBuilder out = new StringBuilder();
        for (int y = 0; y <= lastY; y++) {
            if (y > 0) out.append('\n');
            out.append(g[y], 0, lastX + 1);
        }
        return new Result(out.toString(), removed);
    }
}
