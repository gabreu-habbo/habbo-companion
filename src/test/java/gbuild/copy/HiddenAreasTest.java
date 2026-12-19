package gbuild.copy;

import gbuild.room.RoomModel;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class HiddenAreasTest {

    @Test
    void anAreaHiderHidesItsRectangleEvenWhenOff() {
        // state, root x, root y, width, length, invisibility, wall items, invert
        HiddenAreas.Area a = HiddenAreas.Area.of(List.of(0, 5, 5, 3, 2, 0, 0, 0)).orElseThrow();
        assertTrue(a.hides(5, 5));
        assertTrue(a.hides(7, 6));
        assertFalse(a.hides(8, 5));
        assertFalse(a.hides(5, 7));
    }

    @Test
    void anInvertedHiderThatIsOnHidesEverythingOutside() {
        HiddenAreas.Area on = HiddenAreas.Area.of(List.of(1, 5, 5, 3, 2, 0, 0, 1)).orElseThrow();
        assertFalse(on.hides(6, 6));
        assertTrue(on.hides(0, 0));
        HiddenAreas.Area off = HiddenAreas.Area.of(List.of(0, 5, 5, 3, 2, 0, 0, 1)).orElseThrow();
        assertFalse(off.hides(0, 0));
    }

    @Test
    void dataThatIsNotAnAreaIsIgnored() {
        assertEquals(Optional.empty(), HiddenAreas.Area.of(List.of(1, 2)));
        assertEquals(Optional.empty(), HiddenAreas.Area.of(List.of(1, 5, 5, 0, 0, 0, 0, 0)));
    }

    @Test
    void dropSpotsStayOutOfHiddenSquaresWithTheTriggerSquareToo() {
        RoomModel room = new RoomModel();
        room.setFloorPlan("000000\r000000\r000000\r000000\r");
        // hides x 0..2 on every row: the drop spot and the square right of it (triggers) must both be visible
        HiddenAreas.Area a = HiddenAreas.Area.of(List.of(1, 0, 0, 3, 4, 0, 0, 0)).orElseThrow();
        int[][] s = HiddenAreas.dropSpots(room, List.of(), 1, 1, List.of(a)).orElseThrow();
        int[] reserved = s[0], spot = s[1];
        for (int[] t : new int[][]{reserved, spot, {spot[0] + 1, spot[1]}})
            assertFalse(a.hides(t[0], t[1]), t[0] + "," + t[1] + " is hidden");
    }

    static final java.util.function.IntFunction<int[]> ONE = t -> new int[]{1, 1};

    static void assertFree(RoomModel room, List<HiddenAreas.Area> hidden, java.util.Set<String> covered, int[] t) {
        assertTrue(room.floorLevel(t[0], t[1]) >= 0, t[0] + "," + t[1] + " is not floor");
        assertFalse(covered.contains(t[0] + "," + t[1]), t[0] + "," + t[1] + " has furni");
        for (HiddenAreas.Area a : hidden) assertFalse(a.hides(t[0], t[1]), t[0] + "," + t[1] + " is hidden");
    }

    @Test
    void furniAreDroppedInTheBackCornerNotWhereTheGhostIs() {
        RoomModel room = new RoomModel();
        room.setFloorPlan("00000000\r00000000\r00000000\r00000000\r00000000\r");
        int[][] s = HiddenAreas.cornerSpots(room, List.of(new int[]{6, 3}), ONE, List.of()).orElseThrow();
        assertArrayEquals(new int[]{0, 0}, s[1]);
        assertTrue(s[0][0] + s[0][1] <= 2, "reserved square next to the corner");
        assertFalse(java.util.Arrays.equals(s[0], new int[]{1, 0}), "the trigger square stays free");
    }

    @Test
    void theCornerSkipsSquaresUnderBigFurniWiredsHiddenSquaresAndTheDoor() {
        RoomModel room = new RoomModel();
        room.setFloorPlan("x0000000\r00000000\r00000000\r00000000\r00000000\r");
        room.setDoor(0, 1, 2);
        room.putFloor(new gbuild.room.FloorFurni(1, 77, 1, 0, 0, 0));      // 2x2 at 1,0: covers 1..2, 0..1
        room.putFloor(new gbuild.room.FloorFurni(2, 5, 3, 0, 0, 0));       // a wired at 3,0
        HiddenAreas.Area a = HiddenAreas.Area.of(List.of(1, 4, 0, 2, 1, 0, 0, 0)).orElseThrow(); // hides 4..5, 0
        java.util.function.IntFunction<int[]> dims = t -> t == 77 ? new int[]{2, 2} : new int[]{1, 1};
        int[][] s = HiddenAreas.cornerSpots(room, List.of(), dims, List.of(a)).orElseThrow();
        java.util.Set<String> covered = java.util.Set.of("1,0", "2,0", "1,1", "2,1", "3,0");
        int[] spot = s[1];
        for (int[] t : new int[][]{s[0], spot, {spot[0] + 1, spot[1]}}) assertFree(room, List.of(a), covered, t);
        for (int[] t : new int[][]{s[0], spot, {spot[0] + 1, spot[1]}})
            assertTrue(Math.max(Math.abs(t[0]), Math.abs(t[1] - 1)) > 1, t[0] + "," + t[1] + " is by the door");
    }
}
