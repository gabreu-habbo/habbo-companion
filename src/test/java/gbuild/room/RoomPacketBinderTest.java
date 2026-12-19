package gbuild.room;

import gearth.protocol.HMessage;
import gearth.protocol.HPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RoomPacketBinderTest {

    @Test
    void heightMapFillsStackHeights() {
        HPacket p = new HPacket("HeightMap", HMessage.Direction.TOCLIENT);
        p.appendInt(2).appendInt(4);
        p.appendUShort(0).appendUShort(0x0180).appendUShort(0x0200).appendUShort(0);
        RoomModel m = new RoomModel();
        RoomPacketBinder.readHeightMap(p, m);
        assertEquals(1.5, m.tileTop(1, 0), 1e-9);
        assertEquals(2.0, m.tileTop(0, 1), 1e-9);
    }

    @Test
    void heightMapUpdateChangesOneTile() {
        RoomModel m = new RoomModel();
        m.setStackHeights(2, new int[]{0, 0, 0, 0});
        HPacket p = new HPacket("HeightMapUpdate", HMessage.Direction.TOCLIENT);
        p.appendByte((byte) 1).appendByte((byte) 1).appendByte((byte) 1).appendUShort(0x0300);
        RoomPacketBinder.readHeightMapUpdate(p, m);
        assertEquals(3.0, m.tileTop(1, 1), 1e-9);
    }

    @Test
    void floorHeightMapSetsPlan() {
        HPacket p = new HPacket("FloorHeightMap", HMessage.Direction.TOCLIENT);
        p.appendBoolean(false).appendInt(-1).appendString("x0\r00\r");
        RoomModel m = new RoomModel();
        RoomPacketBinder.readFloorPlan(p, m);
        assertTrue(m.inRoom());
        assertEquals(-1, m.floorLevel(0, 0));
        assertEquals(0, m.floorLevel(1, 1));
    }

    @Test
    void slideMovesEveryFurniInBundle() {
        RoomModel m = new RoomModel();
        m.putFloor(new FloorFurni(5, 1, 1, 1, 0, 0));
        HPacket p = new HPacket("SlideObjectBundle", HMessage.Direction.TOCLIENT);
        p.appendInt(1).appendInt(1).appendInt(2).appendInt(1).appendInt(1)
         .appendInt(5).appendString("0.0").appendString("0.5").appendInt(99);
        RoomPacketBinder.readSlide(p, m);
        assertEquals(new FloorFurni(5, 1, 2, 1, 0.5, 0), m.floor(5).orElseThrow());
    }
}
