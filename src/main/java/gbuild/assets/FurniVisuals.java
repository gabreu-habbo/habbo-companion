package gbuild.assets;

import gbuild.ghost.FurniTurns;
import javafx.scene.image.Image;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Inflater;

/**
 * What a furni looks like, from Habbo's public furni files (the same ones the game client loads): the directions it
 * is drawn in (from its .swf visualization) and its small icon (for the maquete). Fetched once per class in the
 * background, at most two at a time; until known, a furni counts as able to face any way and has no icon.
 */
public final class FurniVisuals {

    public static final String BASE = "https://images.habbo.com/dcr/hof_furni/";

    private final ConcurrentMap<String, Set<Integer>> dirs = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Image> icons = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, FurniLook> looks = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Swf> files = new ConcurrentHashMap<>();
    private final Map<String, Image> pictures = new ConcurrentHashMap<>();
    private final Set<String> asked = ConcurrentHashMap.newKeySet();
    private final ExecutorService pool = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "gbuild-visuals");
        t.setDaemon(true);
        return t;
    });
    private volatile IntFunction<String> classOf = t -> null;
    private volatile java.util.function.ToIntFunction<String> revisionOf = c -> -1;
    private volatile Runnable onIcon = () -> {};

    /** typeId → class name, and class name → furnidata revision (the folder of its files). */
    public void setData(IntFunction<String> classOf, java.util.function.ToIntFunction<String> revisionOf) {
        this.classOf = classOf;
        this.revisionOf = revisionOf;
    }

    /** Called (any thread) when an icon finished loading, to redraw. */
    public void setOnIcon(Runnable r) { onIcon = r == null ? () -> {} : r; }

    /** Turns that keep each furni to its own directions (any direction while unknown). */
    public FurniTurns turns() {
        return (type, wanted) -> {
            String cls = classOf.apply(type);
            return FurniTurns.pick(cls == null ? Set.of() : dirs.getOrDefault(assetName(cls), Set.of()), wanted);
        };
    }

    /** Starts fetching what these classes need (directions and icons); already known or asked ones are skipped. */
    public void prefetch(Collection<String> classes) {
        for (String cls : classes) {
            if (cls == null || !asked.add(cls)) continue;
            int rev = revisionOf.applyAsInt(cls);
            if (rev < 0) { asked.remove(cls); continue; }
            pool.submit(() -> {
                String asset = assetName(cls);
                if (!looks.containsKey(asset)) {
                    byte[] swf = get(BASE + rev + "/" + asset + ".swf");
                    dirs.put(asset, swf == null ? Set.of() : directions(swf));
                    if (swf != null) {
                        Swf file = Swf.parse(swf, asset);
                        files.put(asset, file);
                        looks.put(asset, FurniLook.of(asset, file.text("assets"), file.text("visualization"), file.sizes()));
                        onIcon.run();
                    }
                }
                Image img = new Image(BASE + rev + "/" + iconName(cls) + "_icon.png", false);
                if (!img.isError()) { icons.put(cls, img); onIcon.run(); }
            });
        }
    }

    public void prefetchTypes(Collection<Integer> typeIds) {
        List<String> c = new ArrayList<>();
        for (int t : typeIds) { String n = classOf.apply(t); if (n != null) c.add(n); }
        prefetch(c);
    }

    public Image icon(String cls) { return icons.get(cls); }

    /** Whether every one of these was already asked for and its file could not be read (it never will be). */
    public boolean failed(Collection<String> classes) {
        for (String c : classes) {
            if (revisionOf.applyAsInt(c) < 0) continue;     // no folder known: it cannot be fetched at all
            String asset = assetName(c);
            if (!asked.contains(c) || !dirs.containsKey(asset) || looks.containsKey(asset)) return false;
        }
        return true;
    }

    /** One picture to draw: where its top-left goes from the furni's anchor (size-64 pixels), how opaque, ADD ink. */
    public record Drawn(Image image, double dx, double dy, double alpha, boolean add) {}

    /** The furni as the game draws it facing {@code dir}; null until its file is read. */
    public List<Drawn> drawing(String cls, int dir) {
        String asset = assetName(cls);
        FurniLook look = looks.get(asset);
        Swf file = files.get(asset);
        if (look == null || file == null) return null;
        int color = 0;
        int star = cls.indexOf('*');
        if (star >= 0) try { color = Integer.parseInt(cls.substring(star + 1)); } catch (NumberFormatException ignored) {}
        List<Drawn> out = new ArrayList<>();
        for (FurniLook.Part p : look.parts(dir, color)) {
            Swf.Bitmap b = file.bitmap(p.image());
            if (b == null) continue;
            Image img = pictures.computeIfAbsent(asset + "/" + p.image() + "/" + p.flip() + "/" + p.tint(), k -> picture(b, p.flip(), p.tint()));
            out.add(new Drawn(img, p.dx(), p.dy(), p.alpha(), p.add()));
        }
        return out;
    }

    /** Whether every layer of the furni lies under others (floors, rugs): drawn before the rest. */
    public boolean underlay(String cls, int dir) {
        FurniLook look = looks.get(assetName(cls));
        return look != null && look.underlay(dir);
    }

    private static Image picture(Swf.Bitmap b, boolean flip, int tint) {
        javafx.scene.image.WritableImage img = new javafx.scene.image.WritableImage(b.width(), b.height());
        javafx.scene.image.PixelWriter w = img.getPixelWriter();
        int tr = tint < 0 ? 255 : tint >> 16 & 0xff, tg = tint < 0 ? 255 : tint >> 8 & 0xff, tb = tint < 0 ? 255 : tint & 0xff;
        for (int y = 0; y < b.height(); y++)
            for (int x = 0; x < b.width(); x++) {
                int c = b.argb()[y * b.width() + (flip ? b.width() - 1 - x : x)];
                if (tint >= 0)
                    c = (c & 0xff000000) | ((c >> 16 & 0xff) * tr / 255) << 16 | ((c >> 8 & 0xff) * tg / 255) << 8 | (c & 0xff) * tb / 255;
                w.setArgb(x, y, c);
            }
        return img;
    }

    // ---------------------------------------------------------------- pure parts

    static String assetName(String cls) { int i = cls.indexOf('*'); return i < 0 ? cls : cls.substring(0, i); }

    static String iconName(String cls) { return cls.replace('*', '_'); }

    private static final Pattern VIS = Pattern.compile("<visualization\\s[^>]*size=\"64\"[^>]*>(.*?)</visualization>", Pattern.DOTALL);
    private static final Pattern DIR = Pattern.compile("<direction\\s+id=\"(\\d+)\"");

    /** The directions (0..7) of the size-64 visualization in a furni .swf; empty when they cannot be read. */
    public static Set<Integer> directions(byte[] swf) {
        String text = new String(unpack(swf), StandardCharsets.ISO_8859_1);
        Matcher v = VIS.matcher(text);
        if (!v.find()) return Set.of();
        Set<Integer> out = new TreeSet<>();
        Matcher d = DIR.matcher(v.group(1));
        List<Integer> ids = new ArrayList<>();
        while (d.find()) ids.add(Integer.parseInt(d.group(1)));
        boolean degrees = ids.stream().anyMatch(i -> i > 7);
        for (int id : ids) out.add(degrees ? Math.floorMod(id / 45, 8) : id);
        return out;
    }

    /** SWF body: "CWS" is zlib after the 8-byte header; "FWS" is plain; anything else is taken as it is. */
    static byte[] unpack(byte[] swf) {
        if (swf.length < 8 || swf[0] != 'C' || swf[1] != 'W' || swf[2] != 'S') return swf;
        Inflater inf = new Inflater();
        inf.setInput(swf, 8, swf.length - 8);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        try {
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                out.write(buf, 0, n);
            }
        } catch (Exception e) {
            return new byte[0];
        } finally { inf.end(); }
        return out.toByteArray();
    }

    private static byte[] get(String url) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(5000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0");
            if (c.getResponseCode() != 200) return null;
            try (InputStream in = c.getInputStream()) { return in.readAllBytes(); }
        } catch (Exception e) {
            return null;
        }
    }
}
