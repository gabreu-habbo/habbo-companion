package gbuild.selection;

import gearth.protocol.HPacket;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HighlightPacketsTest {

    private static int[] readAll(HPacket p, int n) {
        p.resetReadIndex();
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = p.readInteger();
        return out;
    }

    @Test
    void onWritesWhiteOutlineWithWallIdsNegative() {
        HPacket p = HighlightPackets.on(List.of(5), List.of(7));
        assertEquals("WiredFurniHighlight", p.packetIncompleteIdentifier());
        assertArrayEquals(new int[]{2, 5, -7, 0, 100, 0xFFFFFF, 0, 0}, readAll(p, 8));
        assertEquals(p.getBytesLength(), p.getReadIndex(), "no extra fields");
    }

    @Test
    void offUsesStrengthZero() {
        HPacket p = HighlightPackets.off(List.of(3, 4), List.of());
        assertArrayEquals(new int[]{2, 3, 4, 0, 0, 0xFFFFFF, 0, 0}, readAll(p, 8));
    }

    @Test
    void transparencyPacketKeepsClicksOnTheFurni() {
        HPacket p = HighlightPackets.transparency(List.of(5), List.of(7), 50);
        assertEquals("WiredFurniTransparency", p.packetIncompleteIdentifier());
        assertArrayEquals(new int[]{2, 5, -7, 50}, readAll(p, 4));
        assertFalse(p.readBoolean(), "clicks must still hit the furni (selection mode)");
        assertEquals(0, p.readInteger(), "no easing");
        assertEquals(p.getBytesLength(), p.getReadIndex());
    }

    @Test
    void transparencyCanLetClicksThrough() {
        HPacket p = HighlightPackets.transparency(List.of(5), List.of(), 0, true);
        assertArrayEquals(new int[]{1, 5, 0}, readAll(p, 3));
        assertTrue(p.readBoolean(), "clicks pass through to whatever is under it");
        assertEquals(0, p.readInteger());
        assertEquals(p.getBytesLength(), p.getReadIndex());
    }
}
