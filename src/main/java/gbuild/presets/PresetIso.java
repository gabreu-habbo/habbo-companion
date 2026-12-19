package gbuild.presets;

import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.furni.PresetFurni;
import gbuild.ghost.Footprint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Geometry of the import maquete: one block per preset furni the game knows (the same ones the ghost shows), in
 * Habbo's isometric view, sorted back to front. A block is as tall as the gap to what is stacked on it.
 */
public final class PresetIso {

    public enum Kind { FURNI, TRIGGER, EFFECT, CONDITION, EXTRA, SELECTOR, VARIABLE }

    /** A block: its tiles (x, y, w, h after turning), its height z, how tall it is drawn and the way it faces. */
    public record Box(String cls, int x, int y, int w, int h, double z, double height, Kind kind, int dir) {
        boolean overlaps(Box o) { return x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h; }
    }

    public static final double TILE_W = 64, TILE_H = 32;
    /** Drawn height of a block with nothing on top. */
    public static final double FURNI_HEIGHT = 1.0, WIRED_HEIGHT = 0.5, MIN_HEIGHT = 0.08, MAX_HEIGHT = 2.0;

    private PresetIso() {}

    public static List<Box> boxes(PresetConfig cfg, Function<String, int[]> dims) {
        return boxes(cfg, dims, cls -> true);
    }

    public static List<Box> boxes(PresetConfig cfg, Function<String, int[]> dims, Predicate<String> known) {
        List<Box> flat = new ArrayList<>();
        for (PresetFurni f : cfg.getFurniture()) {
            if (!known.test(f.getClassName())) continue;
            int[] d = dims.apply(f.getClassName());
            Footprint fp = Footprint.of(f.getLocation().getX(), f.getLocation().getY(), f.getRotation(),
                    d == null ? new int[]{1, 1} : d);
            Kind k = kind(f.getClassName());
            flat.add(new Box(f.getClassName(), fp.x(), fp.y(), fp.w(), fp.h(), f.getLocation().getZ(),
                    k == Kind.FURNI ? FURNI_HEIGHT : WIRED_HEIGHT, k, f.getRotation()));
        }
        List<Box> out = new ArrayList<>();
        for (Box b : flat) {
            double gap = Double.MAX_VALUE;
            for (Box o : flat) if (o != b && o.z() > b.z() + 1e-6 && b.overlaps(o)) gap = Math.min(gap, o.z() - b.z());
            double h = gap == Double.MAX_VALUE ? b.height() : Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, gap));
            out.add(new Box(b.cls(), b.x(), b.y(), b.w(), b.h(), b.z(), h, b.kind(), b.dir()));
        }
        out.sort(Comparator.comparingInt((Box b) -> b.x() + b.w() + b.y() + b.h()).thenComparingDouble(Box::z));
        return out;
    }

    static Kind kind(String cls) {
        if (cls.startsWith("wf_trg_")) return Kind.TRIGGER;
        if (cls.startsWith("wf_act_")) return Kind.EFFECT;
        if (cls.startsWith("wf_cnd_")) return Kind.CONDITION;
        if (cls.startsWith("wf_xtra_")) return Kind.EXTRA;
        if (cls.startsWith("wf_slc_")) return Kind.SELECTOR;
        if (cls.startsWith("wf_var_")) return Kind.VARIABLE;
        return Kind.FURNI;
    }

    /** Where the game hangs a furni's pictures from: the center of its first square, at its height. */
    public static double[] anchor(int x, int y, double z) { return screen(x + 0.5, y + 0.5, z); }

    /** Screen point of room point (x, y, z): x grows right-down, y left-down, z up (one unit = one tile height). */
    public static double[] screen(double x, double y, double z) {
        return new double[]{(x - y) * TILE_W / 2, (x + y) * TILE_H / 2 - z * TILE_H};
    }
}
