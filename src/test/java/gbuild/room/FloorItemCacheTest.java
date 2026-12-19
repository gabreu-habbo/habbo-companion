package gbuild.room;

import gearth.extensions.parsers.HFloorItem;
import gearth.protocol.HPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FloorItemCacheTest {

    static HFloorItem item(int id, int x, int y, String z, String sizeZ) {
        HPacket p = new HPacket(0);
        p.appendInt(id); p.appendInt(3000); p.appendInt(x); p.appendInt(y); p.appendInt(0);
        p.appendString(z); p.appendString(sizeZ);
        p.appendInt(0); p.appendInt(0); p.appendString("0");
        p.appendInt(-1); p.appendInt(0); p.appendInt(7);
        return new HFloorItem(p);
    }

    @Test
    void keepsTheLastFullItemPerId() {
        FloorItemCache c = new FloorItemCache();
        c.put(item(1, 2, 3, "0.0", "1.0"));
        c.put(item(1, 4, 5, "0.0", "1.0"));
        assertEquals(4, c.get(1).orElseThrow().getTile().getX());
        c.remove(1);
        assertTrue(c.get(1).isEmpty());
    }

    @Test
    void clearForgetsAll() {
        FloorItemCache c = new FloorItemCache();
        c.put(item(1, 2, 3, "0.0", "1.0"));
        c.clear();
        assertTrue(c.get(1).isEmpty());
    }

    @Test
    void readsTheFurniHeight() {
        assertEquals(1.25, RoomPacketBinder.sizeZ(item(1, 2, 3, "0.5", "1.25")), 1e-9);
        assertEquals(0.0, RoomPacketBinder.sizeZ(item(1, 2, 3, "0.5", "0")), 1e-9);
    }

    @Test
    void recordingAnItemFillsModelCacheAndHeight() {
        RoomModel m = new RoomModel();
        FloorItemCache c = new FloorItemCache();
        RoomPacketBinder.record(item(9, 2, 3, "0.5", "2.0"), m, c);
        assertEquals(2.0, m.sizeZ(9), 1e-9);
        assertTrue(c.get(9).isPresent());
        assertEquals(new FloorFurni(9, 3000, 2, 3, 0.5, 0), m.floor(9).orElseThrow());
    }
}
