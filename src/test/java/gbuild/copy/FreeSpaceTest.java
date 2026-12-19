package gbuild.copy;

import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class FreeSpaceTest {

    final RoomModel room = new RoomModel();

    @Test
    void skipsFurniAndGhostTiles() {
        room.setFloorPlan("000\r000\r000\r");
        room.putFloor(new FloorFurni(1, 5, 1, 0, 0, 0));
        Optional<int[]> p = FreeSpace.near(room, List.of(new int[]{1, 1}, new int[]{0, 0}), 1, 1);
        assertArrayEquals(new int[]{2, 0}, p.orElseThrow());
    }

    @Test
    void nearestFirstThenTopLeft() {
        room.setFloorPlan("00000\r00000\r00000\r00000\r00000\r");
        assertArrayEquals(new int[]{2, 2}, FreeSpace.near(room, List.of(), 2, 2).orElseThrow());
        assertArrayEquals(new int[]{1, 1}, FreeSpace.near(room, List.<int[]>of(new int[]{2, 2}), 2, 2).orElseThrow());
    }

    @Test
    void emptyWhenRoomFull() {
        room.setFloorPlan("0x\r");
        room.putFloor(new FloorFurni(1, 5, 0, 0, 0, 0));
        assertTrue(FreeSpace.near(room, List.of(), 0, 0).isEmpty());
    }
}
