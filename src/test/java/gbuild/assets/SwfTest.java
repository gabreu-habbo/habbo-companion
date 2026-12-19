package gbuild.assets;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.Deflater;

import static org.junit.jupiter.api.Assertions.*;

class SwfTest {

    /** A tiny furni-like swf: one XML binary, one 2x1 picture, their class names. */
    static byte[] sample(boolean compressed) {
        ByteArrayOutputStream tags = new ByteArrayOutputStream();
        byte[] xml = "<assets><asset name=\"x_64_a_2_0\" x=\"3\" y=\"4\"/></assets>".getBytes(StandardCharsets.ISO_8859_1);
        ByteArrayOutputStream bin = new ByteArrayOutputStream();
        u16(bin, 1); u32(bin, 0); bin.writeBytes(xml);
        tag(tags, 87, bin.toByteArray());
        // 2x1, premultiplied ARGB: opaque red, then half-transparent white (premultiplied 0x80808080)
        byte[] px = {(byte) 0xff, (byte) 0xff, 0, 0, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80};
        ByteArrayOutputStream img = new ByteArrayOutputStream();
        u16(img, 2); img.write(5); u16(img, 2); u16(img, 1); img.writeBytes(zip(px));
        tag(tags, 36, img.toByteArray());
        ByteArrayOutputStream sym = new ByteArrayOutputStream();
        u16(sym, 2);
        u16(sym, 1); sym.writeBytes("x_x_assets\0".getBytes(StandardCharsets.ISO_8859_1));
        u16(sym, 2); sym.writeBytes("x_x_64_a_2_0\0".getBytes(StandardCharsets.ISO_8859_1));
        tag(tags, 76, sym.toByteArray());
        tag(tags, 0, new byte[0]);
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(0); // RECT with nbits = 0: one byte
        u16(body, 0x1800); u16(body, 1);
        body.writeBytes(tags.toByteArray());
        byte[] b = body.toByteArray();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(compressed ? "CWS".getBytes() : "FWS".getBytes());
        out.write(10);
        u32(out, b.length + 8);
        out.writeBytes(compressed ? zip(b) : b);
        return out.toByteArray();
    }

    @Test
    void readsPicturesAndXmlByName() {
        for (boolean c : new boolean[]{false, true}) {
            Swf swf = Swf.parse(sample(c), "x");
            assertEquals("<assets><asset name=\"x_64_a_2_0\" x=\"3\" y=\"4\"/></assets>", swf.text("assets"));
            Swf.Bitmap b = swf.bitmap("x_64_a_2_0");
            assertNotNull(b);
            assertEquals(2, b.width());
            assertEquals(1, b.height());
            assertEquals(0xffff0000, b.argb()[0]);
            assertEquals(0x80ffffff, b.argb()[1], "premultiplied white comes back as plain white");
        }
    }

    @Test
    void brokenFilesGiveAnEmptySwf() {
        Swf swf = Swf.parse(new byte[]{1, 2, 3}, "x");
        assertNull(swf.bitmap("x_64_a_2_0"));
        assertNull(swf.text("assets"));
    }

    static void tag(ByteArrayOutputStream o, int code, byte[] data) {
        u16(o, code << 6 | 0x3f);
        u32(o, data.length);
        o.writeBytes(data);
    }

    static void u16(ByteArrayOutputStream o, int v) { o.write(v & 0xff); o.write(v >> 8 & 0xff); }

    static void u32(ByteArrayOutputStream o, int v) { u16(o, v & 0xffff); u16(o, v >>> 16); }

    static byte[] zip(byte[] in) {
        Deflater d = new Deflater();
        d.setInput(in);
        d.finish();
        byte[] buf = new byte[in.length + 64];
        int n = d.deflate(buf);
        d.end();
        return java.util.Arrays.copyOf(buf, n);
    }
}
