package gbuild.ghost;

import java.util.ArrayList;
import java.util.List;

/** The tiles a floor furni covers: anchored at (x, y), w along x and h along y (furnidata dims, swapped facing 2/6). */
public record Footprint(int x, int y, int w, int h) {

    public static Footprint of(int x, int y, int dir, int[] dims) {
        boolean side = Math.floorMod(dir, 8) == 2 || Math.floorMod(dir, 8) == 6;
        return side ? new Footprint(x, y, dims[1], dims[0]) : new Footprint(x, y, dims[0], dims[1]);
    }

    public List<int[]> tiles() {
        List<int[]> out = new ArrayList<>(w * h);
        for (int dy = 0; dy < h; dy++)
            for (int dx = 0; dx < w; dx++) out.add(new int[]{x + dx, y + dy});
        return out;
    }

    public boolean contains(int tx, int ty) {
        return tx >= x && tx < x + w && ty >= y && ty < y + h;
    }
}
