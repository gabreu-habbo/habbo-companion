package gbuild.assets;

import gbuild.ghost.FurniTurns;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How the game draws a furni at size 64: for a direction (and color), the pictures of its layers in drawing order,
 * each placed relative to the furni's anchor (the center of its first square, at its height). Read from the
 * furni's assets and visualization XML; the shadow and animation frames other than the first are left out.
 */
public final class FurniLook {

    /**
     * One layer: picture name, where its top-left goes from the anchor (already mirrored when {@code flip}), how
     * opaque, whether it adds light (ink ADD), and the color it is tinted with (-1: none).
     */
    public record Part(String image, int dx, int dy, boolean flip, double alpha, boolean add, int tint) {}

    private record Asset(int x, int y, boolean flip, String source) {}

    private record Layer(int z, double alpha, boolean add) {}

    private final String name;
    private final Map<String, Asset> assets;
    private final Map<String, int[]> sizes;
    private final int layerCount;
    private final Map<Integer, Layer> layers;
    private final Map<Integer, Map<Integer, Integer>> dirZ;       // direction → layer → z
    private final Set<Integer> directions;
    private final Map<Integer, Map<Integer, Integer>> colors;     // color id → layer → rgb

    private FurniLook(String name, Map<String, Asset> assets, Map<String, int[]> sizes, int layerCount,
                      Map<Integer, Layer> layers, Map<Integer, Map<Integer, Integer>> dirZ, Set<Integer> directions,
                      Map<Integer, Map<Integer, Integer>> colors) {
        this.name = name;
        this.assets = assets;
        this.sizes = sizes;
        this.layerCount = layerCount;
        this.layers = layers;
        this.dirZ = dirZ;
        this.directions = directions;
        this.colors = colors;
    }

    private static final Pattern ASSET = Pattern.compile("<asset\\s([^>]*?)/?>");
    private static final Pattern VIS64 = Pattern.compile("<visualization\\s([^>]*size=\"64\"[^>]*)>(.*?)</visualization>", Pattern.DOTALL);
    private static final Pattern LAYERS = Pattern.compile("<layers>(.*?)</layers>", Pattern.DOTALL);
    private static final Pattern LAYER = Pattern.compile("<layer\\s([^>]*?)/?>");
    private static final Pattern DIRECTIONS = Pattern.compile("<directions>(.*?)</directions>", Pattern.DOTALL);
    private static final Pattern DIRECTION = Pattern.compile("<direction\\s+id=\"(\\d+)\"\\s*(?:/>|>(.*?)</direction>)", Pattern.DOTALL);
    private static final Pattern COLOR = Pattern.compile("<color\\s+id=\"(\\d+)\"\\s*>(.*?)</color>", Pattern.DOTALL);
    private static final Pattern COLOR_LAYER = Pattern.compile("<colorLayer\\s([^>]*?)/?>");

    /** {@code name}: the asset name (class without "*color"); {@code sizes}: picture name → {width, height}. */
    public static FurniLook of(String name, String assetsXml, String visXml, Map<String, int[]> sizes) {
        Map<String, Asset> assets = new HashMap<>();
        if (assetsXml != null) {
            Matcher m = ASSET.matcher(assetsXml);
            while (m.find()) {
                String a = m.group(1), n = attr(a, "name");
                if (n == null) continue;
                assets.put(n, new Asset(num(attr(a, "x"), 0), num(attr(a, "y"), 0), "1".equals(attr(a, "flipH")), attr(a, "source")));
            }
        }
        int layerCount = 0;
        Map<Integer, Layer> layers = new HashMap<>();
        Map<Integer, Map<Integer, Integer>> dirZ = new HashMap<>();
        Set<Integer> dirs = new TreeSet<>();
        Map<Integer, Map<Integer, Integer>> colors = new HashMap<>();
        Matcher v = visXml == null ? null : VIS64.matcher(visXml);
        if (v != null && v.find()) {
            layerCount = num(attr(v.group(1), "layerCount"), 0);
            String body = v.group(2);
            Matcher ls = LAYERS.matcher(body);
            if (ls.find()) {
                Matcher l = LAYER.matcher(ls.group(1));
                while (l.find()) {
                    String a = l.group(1);
                    layers.put(num(attr(a, "id"), -1), new Layer(num(attr(a, "z"), 0),
                            num(attr(a, "alpha"), 255) / 255.0, "ADD".equalsIgnoreCase(attr(a, "ink"))));
                }
            }
            Matcher ds = DIRECTIONS.matcher(body);
            if (ds.find()) {
                Matcher d = DIRECTION.matcher(ds.group(1));
                while (d.find()) {
                    int id = Integer.parseInt(d.group(1));
                    dirs.add(id);
                    if (d.group(2) == null) continue;
                    Matcher l = LAYER.matcher(d.group(2));
                    while (l.find()) {
                        String z = attr(l.group(1), "z");
                        if (z != null) dirZ.computeIfAbsent(id, k -> new HashMap<>()).put(num(attr(l.group(1), "id"), -1), num(z, 0));
                    }
                }
            }
            Matcher c = COLOR.matcher(body);
            while (c.find()) {
                Map<Integer, Integer> byLayer = new HashMap<>();
                Matcher cl = COLOR_LAYER.matcher(c.group(2));
                while (cl.find()) {
                    String rgb = attr(cl.group(1), "color");
                    try { if (rgb != null) byLayer.put(num(attr(cl.group(1), "id"), -1), Integer.parseInt(rgb, 16)); }
                    catch (NumberFormatException ignored) {}
                }
                colors.put(Integer.parseInt(c.group(1)), byLayer);
            }
        }
        return new FurniLook(name, assets, sizes, layerCount, layers, dirZ, dirs, colors);
    }

    public Set<Integer> directions() { return directions; }

    /** The layers to draw for direction {@code dir} (or the nearest one the furni has) and color {@code color}. */
    public List<Part> parts(int dir, int color) {
        int d = FurniTurns.pick(directions, dir);
        List<Part> out = new ArrayList<>();
        List<Integer> zs = new ArrayList<>();
        for (int i = 0; i < Math.min(layerCount, 26); i++) {
            Asset a = assets.get(name + "_64_" + (char) ('a' + i) + "_" + d + "_0");
            if (a == null) continue;
            String image = a.source() != null ? a.source() : name + "_64_" + (char) ('a' + i) + "_" + d + "_0";
            int[] size = sizes.get(image);
            if (size == null) continue;
            Layer l = layers.getOrDefault(i, new Layer(0, 1.0, false));
            int z = dirZ.getOrDefault(d, Map.of()).getOrDefault(i, l.z());
            int tint = colors.getOrDefault(color, Map.of()).getOrDefault(i, -1);
            Part p = new Part(image, a.flip() ? a.x() - size[0] : -a.x(), -a.y(), a.flip(), l.alpha(), l.add(), tint);
            int at = 0;
            while (at < zs.size() && zs.get(at) <= z) at++;
            zs.add(at, z);
            out.add(at, p);
        }
        return out;
    }

    /** True when every layer facing {@code dir} sits under ordinary ones (negative z): floors, rugs, tiles. */
    public boolean underlay(int dir) {
        int d = FurniTurns.pick(directions, dir);
        boolean any = false;
        for (int i = 0; i < layerCount; i++) {
            if (!assets.containsKey(name + "_64_" + (char) ('a' + i) + "_" + d + "_0")) continue;
            any = true;
            int z = dirZ.getOrDefault(d, Map.of()).getOrDefault(i, layers.getOrDefault(i, new Layer(0, 1, false)).z());
            if (z >= 0) return false;
        }
        return any;
    }

    private static String attr(String tag, String name) {
        Matcher m = Pattern.compile("(?:^|\\s)" + name + "=\"([^\"]*)\"").matcher(tag);
        return m.find() ? m.group(1) : null;
    }

    private static int num(String s, int def) {
        if (s == null) return def;
        try { return (int) Math.round(Double.parseDouble(s)); } catch (NumberFormatException e) { return def; }
    }
}
