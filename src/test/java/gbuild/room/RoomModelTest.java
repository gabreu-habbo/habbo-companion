package gbuild.room;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class RoomModelTest {

    @Test
    void atReturnsFurniOnTileSortedByHeight() {
        RoomModel m = new RoomModel();
        m.putFloor(new FloorFurni(1, 10, 2, 3, 1.5, 0));
        m.putFloor(new FloorFurni(2, 10, 2, 3, 0.0, 0));
        m.putFloor(new FloorFurni(3, 10, 4, 4, 0.0, 0));
        List<FloorFurni> at = m.at(2, 3);
        assertEquals(List.of(2, 1), at.stream().map(FloorFurni::id).toList());
    }

    @Test
    void tileTopDecodesStackHeight() {
        RoomModel m = new RoomModel();
        m.setStackHeights(2, new int[]{0, 0x4180, 0x0100, 0});
        assertEquals(1.5, m.tileTop(1, 0), 1e-9);
        assertEquals(1.0, m.tileTop(0, 1), 1e-9);
        assertEquals(0.0, m.tileTop(9, 9), 1e-9, "outside the map is 0");
    }

    @Test
    void floorPlanMarksHoles() {
        RoomModel m = new RoomModel();
        m.setFloorPlan("x00\r000\r");
        assertEquals('x', m.floorChar(0, 0));
        assertEquals('0', m.floorChar(1, 0));
        assertEquals('x', m.floorChar(5, 5), "outside the plan is a hole");
        assertEquals(3, m.width());
        assertEquals(2, m.height());
    }

    @Test
    void removingFurniNotifiesAndForgetsIt() {
        RoomModel m = new RoomModel();
        m.putFloor(new FloorFurni(7, 1, 0, 0, 0, 0));
        AtomicInteger calls = new AtomicInteger();
        m.addListener(calls::incrementAndGet);
        m.removeFloor(7);
        assertTrue(m.floor(7).isEmpty());
        assertEquals(1, calls.get());
    }

    @Test
    void movingFurniUpdatesPosition() {
        RoomModel m = new RoomModel();
        m.putFloor(new FloorFurni(7, 1, 0, 0, 0, 2));
        m.moveFloor(7, 3, 4, 1.25);
        assertEquals(new FloorFurni(7, 1, 3, 4, 1.25, 2), m.floor(7).orElseThrow());
    }

    @Test
    void resetClearsEverything() {
        RoomModel m = new RoomModel();
        m.setFloorPlan("00\r");
        m.putFloor(new FloorFurni(1, 1, 0, 0, 0, 0));
        m.putWall(new WallFurni(2, 5, WallLocation.parse(":w=0,0 l=1,1 l")));
        m.reset();
        assertFalse(m.inRoom());
        assertTrue(m.floor().isEmpty());
        assertTrue(m.wall().isEmpty());
    }

    @Test
    void removeFloorForgetsSize() {
        RoomModel m = new RoomModel();
        m.putFloor(new FloorFurni(1, 10, 0, 0, 0, 0));
        m.putSizeZ(1, 1.5);
        assertEquals(1.5, m.sizeZ(1), 1e-9);
        m.removeFloor(1);
        assertEquals(0, m.sizeZ(1), 1e-9);
    }

    @Test
    void resetForgetsSizes() {
        RoomModel m = new RoomModel();
        m.putSizeZ(1, 1.5);
        m.reset();
        assertEquals(0, m.sizeZ(1), 1e-9);
    }

    @Test
    void aLaterPartialObjectsListAddsInsteadOfReplacingTheRoom() {
        RoomModel m = new RoomModel();
        m.setFloorPlan("000\r000\r");
        assertTrue(m.receiveFloor(List.of(new FloorFurni(1, 5, 0, 0, 0, 0), new FloorFurni(2, 5, 1, 0, 0, 0))));
        // an area hider or a wired shows one furni again: the game sends a list with only that one
        assertFalse(m.receiveFloor(List.of(new FloorFurni(3, 5, 2, 1, 0, 0))));
        assertEquals(3, m.floor().size());

        m.setFloorPlan("000\r000\r");                           // the room loads again: its list is the whole room
        assertTrue(m.receiveFloor(List.of(new FloorFurni(3, 5, 2, 1, 0, 0))));
        assertEquals(List.of(3), m.floor().stream().map(FloorFurni::id).toList());
    }

    @Test
    void wallItemsWorkTheSameWay() {
        RoomModel m = new RoomModel();
        m.setFloorPlan("000\r");
        WallLocation l = WallLocation.tryParse(":w=1,2 l=3,4 l");
        assertTrue(m.receiveWall(List.of(new WallFurni(1, 7, l))));
        assertFalse(m.receiveWall(List.of(new WallFurni(2, 7, l))));
        assertEquals(2, m.wall().size());
        m.reset();
        assertTrue(m.receiveWall(List.of(new WallFurni(2, 7, l))));
        assertEquals(1, m.wall().size());
    }
}
