package gbuild.assets;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.zip.Deflater;

import static org.junit.jupiter.api.Assertions.*;

class FurniVisualsTest {

    static final String XML = "<visualizationData type=\"sofa\"><graphics>"
            + "<visualization size=\"32\" layerCount=\"2\" angle=\"45\"><directions><direction id=\"0\"/></directions></visualization>"
            + "<visualization size=\"64\" layerCount=\"2\" angle=\"45\"><layers/><directions>"
            + "<direction id=\"2\"/><direction id=\"4\"><layers/></direction></directions></visualization>"
            + "</graphics></visualizationData>";

    /** A compressed SWF ("CWS"): 8 header bytes, then zlib of the rest. */
    static byte[] cws(String body) {
        byte[] raw = ("xxxxxxxx" + body).getBytes(StandardCharsets.ISO_8859_1);
        Deflater d = new Deflater();
        d.setInput(raw, 8, raw.length - 8);
        d.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write('C'); out.write('W'); out.write('S'); out.write(10);
        out.write(0); out.write(0); out.write(0); out.write(0);
        byte[] buf = new byte[4096];
        while (!d.finished()) { int n = d.deflate(buf); out.write(buf, 0, n); }
        return out.toByteArray();
    }

    @Test
    void readsTheDirectionsOfTheBigVisualization() {
        assertEquals(Set.of(2, 4), FurniVisuals.directions(cws("junk" + XML + "junk")));
    }

    @Test
    void degreesBecomeHabboDirections() {
        String xml = XML.replace("id=\"2\"", "id=\"90\"").replace("id=\"4\"", "id=\"180\"");
        assertEquals(Set.of(2, 4), FurniVisuals.directions(("FWS" + "\0\0\0\0\0" + xml).getBytes(StandardCharsets.ISO_8859_1)));
    }

    @Test
    void unknownOrBrokenIsEmpty() {
        assertEquals(Set.of(), FurniVisuals.directions("nothing here".getBytes(StandardCharsets.ISO_8859_1)));
        assertEquals(Set.of(), FurniVisuals.directions(new byte[]{'C', 'W', 'S', 1, 0, 0, 0, 0, 9, 9, 9}));
    }

    @Test
    void assetNamesDropTheColour() {
        assertEquals("sofa_silo", FurniVisuals.assetName("sofa_silo*3"));
        assertEquals("sofa_silo_3", FurniVisuals.iconName("sofa_silo*3"));
        assertEquals("chair", FurniVisuals.iconName("chair"));
    }
}
