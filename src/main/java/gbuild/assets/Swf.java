package gbuild.assets;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.Inflater;

/**
 * The parts of a Habbo furni .swf the maquete needs: its pictures (DefineBitsLossless/2) and its XML texts
 * (DefineBinaryData), by the names its SymbolClass gives them, without the "asset_" prefix the client adds.
 * Anything it cannot read is simply missing.
 */
public final class Swf {

    /** A picture as plain (not premultiplied) ARGB pixels, row by row. */
    public record Bitmap(int width, int height, int[] argb) {}

    private final String asset;
    private final Map<String, Bitmap> bitmaps = new HashMap<>();
    private final Map<String, String> texts = new HashMap<>();

    private Swf(String asset) { this.asset = asset; }

    public static Swf parse(byte[] file, String asset) {
        Swf swf = new Swf(asset);
        try {
            swf.read(FurniVisuals.unpack(file), file.length >= 3 && file[0] == 'C' ? 0 : 8);
        } catch (RuntimeException ignored) {
            // a broken file keeps what was read before the break
        }
        return swf;
    }

    /** XML text by kind: "assets", "visualization", "logic". */
    public String text(String kind) { return texts.get(asset + "_" + kind); }

    public Bitmap bitmap(String name) { return bitmaps.get(name); }

    public Map<String, int[]> sizes() {
        Map<String, int[]> out = new HashMap<>();
        bitmaps.forEach((n, b) -> out.put(n, new int[]{b.width(), b.height()}));
        return out;
    }

    private void read(byte[] b, int start) {
        if (b.length < start + 1) return;
        int nbits = (b[start] & 0xff) >> 3;
        int p = start + (5 + 4 * nbits + 7) / 8 + 4;
        Map<Integer, Bitmap> pics = new HashMap<>();
        Map<Integer, String> bins = new HashMap<>();
        while (p + 2 <= b.length) {
            int cl = u16(b, p);
            p += 2;
            int code = cl >> 6, len = cl & 0x3f;
            if (len == 0x3f) { len = u32(b, p); p += 4; }
            if (len < 0 || p + len > b.length) break;
            switch (code) {
                case 20, 36 -> { Bitmap bm = bitmap(b, p, len, code == 36); if (bm != null) pics.put(u16(b, p), bm); }
                case 87 -> bins.put(u16(b, p), new String(b, p + 6, len - 6, StandardCharsets.ISO_8859_1));
                case 76 -> {
                    int n = u16(b, p), q = p + 2;
                    for (int i = 0; i < n; i++) {
                        int id = u16(b, q);
                        q += 2;
                        int e = q;
                        while (b[e] != 0) e++;
                        String name = new String(b, q, e - q, StandardCharsets.ISO_8859_1);
                        q = e + 1;
                        if (name.startsWith(asset + "_")) name = name.substring(asset.length() + 1);
                        if (pics.containsKey(id)) bitmaps.put(name, pics.get(id));
                        if (bins.containsKey(id)) texts.put(name, bins.get(id));
                    }
                }
                case 0 -> { return; }
                default -> {}
            }
            p += len;
        }
    }

    private static Bitmap bitmap(byte[] b, int p, int len, boolean alpha) {
        int format = b[p + 2] & 0xff, w = u16(b, p + 3), h = u16(b, p + 5);
        if (w <= 0 || h <= 0 || w * h > 4_000_000) return null;
        int[] out = new int[w * h];
        if (format == 5) {
            byte[] px = inflate(b, p + 7, len - 7, w * h * 4);
            if (px.length < w * h * 4) return null;
            for (int i = 0; i < w * h; i++)
                out[i] = color(alpha ? px[i * 4] & 0xff : 255, px[i * 4 + 1] & 0xff, px[i * 4 + 2] & 0xff, px[i * 4 + 3] & 0xff, alpha);
        } else if (format == 3) {
            int n = (b[p + 7] & 0xff) + 1, entry = alpha ? 4 : 3, row = (w + 3) & ~3;
            byte[] d = inflate(b, p + 8, len - 8, n * entry + row * h);
            if (d.length < n * entry + row * h) return null;
            int[] pal = new int[n];
            for (int i = 0; i < n; i++)
                pal[i] = color(alpha ? d[i * entry + 3] & 0xff : 255, d[i * entry] & 0xff, d[i * entry + 1] & 0xff, d[i * entry + 2] & 0xff, alpha);
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    int idx = d[n * entry + y * row + x] & 0xff;
                    out[y * w + x] = idx < n ? pal[idx] : 0;
                }
        } else return null;
        return new Bitmap(w, h, out);
    }

    /** ARGB from (premultiplied, when the picture has alpha) channels. */
    private static int color(int a, int r, int g, int bl, boolean premultiplied) {
        if (a == 0) return 0;
        if (premultiplied && a < 255) {
            r = Math.min(255, r * 255 / a);
            g = Math.min(255, g * 255 / a);
            bl = Math.min(255, bl * 255 / a);
        }
        return a << 24 | r << 16 | g << 8 | bl;
    }

    private static byte[] inflate(byte[] b, int off, int len, int expected) {
        Inflater inf = new Inflater();
        inf.setInput(b, off, len);
        ByteArrayOutputStream out = new ByteArrayOutputStream(expected);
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

    private static int u16(byte[] b, int p) { return (b[p] & 0xff) | (b[p + 1] & 0xff) << 8; }

    private static int u32(byte[] b, int p) { return u16(b, p) | u16(b, p + 2) << 16; }
}
