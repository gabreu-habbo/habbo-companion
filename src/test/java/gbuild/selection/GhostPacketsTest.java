package gbuild.selection;

import gearth.extensions.parsers.HFloorItem;
import gearth.protocol.HPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GhostPacketsTest {

    /** A real-looking floor item: built by writing the ObjectAdd layout and parsing it back. */
    static HFloorItem item(int id, int type, int x, int y, String z, int dir) {
        HPacket p = new HPacket(0);
        p.appendInt(id); p.appendInt(type); p.appendInt(x); p.appendInt(y); p.appendInt(dir);
        p.appendString(z); p.appendString("1.0");
        p.appendInt(0); p.appendInt(0); p.appendString("0"); // extra, stuff category 0 (legacy string)
        p.appendInt(-1); p.appendInt(0); p.appendInt(7);      // seconds to expiration, usage policy, owner id
        return new HFloorItem(p);
    }

    @Test
    void addPlacesCopyAtGivenSpot() {
        HPacket p = GhostPackets.add(item(10, 3000, 1, 1, "0.0", 0), 2_000_000_011, 5, 6, 1.25, 2);
        assertEquals("ObjectAdd", p.packetIncompleteIdentifier());
        HFloorItem g = new HFloorItem(p);
        assertEquals(2_000_000_011, g.getId());
        assertEquals(3000, g.getTypeId());
        assertEquals(5, g.getTile().getX());
        assertEquals(6, g.getTile().getY());
        assertEquals(1.25, g.getTile().getZ(), 1e-9);
        assertEquals(2, g.getFacing().ordinal());
        assertEquals("", p.readString(), "owner name");
    }

    @Test
    void updateIsObjectUpdateWithSameLayout() {
        HPacket p = GhostPackets.update(item(10, 3000, 1, 1, "0.0", 0), 2_000_000_011, 3, 4, 0.5, 4);
        assertEquals("ObjectUpdate", p.packetIncompleteIdentifier());
        HFloorItem g = new HFloorItem(p);
        assertEquals(2_000_000_011, g.getId());
        assertEquals(3, g.getTile().getX());
        assertEquals(4, g.getTile().getY());
        assertEquals(0.5, g.getTile().getZ(), 1e-9);
        assertEquals(4, g.getFacing().ordinal());
        assertEquals(p.getBytesLength(), p.getReadIndex(), "no owner name in an update");
    }

    @Test
    void slideCarriesOneObjectWithZStrings() {
        HPacket p = GhostPackets.slide(2_000_000_011, 1, 2, 0.5, 3, 4, 1.0);
        assertEquals("SlideObjectBundle", p.packetIncompleteIdentifier());
        assertEquals(1, p.readInteger()); assertEquals(2, p.readInteger());
        assertEquals(3, p.readInteger()); assertEquals(4, p.readInteger());
        assertEquals(1, p.readInteger());
        assertEquals(2_000_000_011, p.readInteger());
        assertEquals("0.5", p.readString());
        assertEquals("1.0", p.readString());
        assertEquals(0, p.readInteger(), "roller id");
        assertEquals(0, p.readInteger(), "no avatar");
        assertEquals(p.getBytesLength(), p.getReadIndex());
    }

    @Test
    void zStringsKeepTwoDecimals() {
        assertEquals("1.25", GhostPackets.z(1.25));
        assertEquals("0.0", GhostPackets.z(0));
        assertEquals("2.1", GhostPackets.z(2.1000000001));
    }
}
