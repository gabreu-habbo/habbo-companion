package gbuild.presets;

import gbuild.ghost.FurniSizes;
import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AreaTest {

    @Test
    void furniWithATileInsideTheRectangle() {
        RoomModel room = new RoomModel();
        room.setFloorPlan("000000\r000000\r000000\r000000\r");
        room.putFloor(new FloorFurni(1, 5, 1, 1, 0, 0));   // inside
        room.putFloor(new FloorFurni(2, 6, 0, 0, 0, 0));   // 2x2 from (0,0): reaches (1,1)
        room.putFloor(new FloorFurni(3, 5, 4, 3, 0, 0));   // outside
        FurniSizes sizes = type -> type == 6 ? new int[]{2, 2} : new int[]{1, 1};
        assertEquals(Set.of(1, 2), Area.floorIds(room, sizes, 3, 2, 1, 1));   // corners in any order
    }

    @Test
    void tilePickTakesOneTileThenLetsGo() {
        TilePick pick = new TilePick();
        List<String> got = new ArrayList<>();
        assertFalse(pick.offer(1, 2), "nobody waits: the walk goes on");
        pick.await((x, y) -> got.add(x + "," + y));
        assertTrue(pick.waiting());
        assertTrue(pick.offer(3, 4));
        assertFalse(pick.offer(5, 6));
        assertEquals(List.of("3,4"), got);
        pick.await((x, y) -> got.add("again"));
        pick.cancel();
        assertFalse(pick.offer(7, 8));
    }
}
