package gbuild.move;

import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HeightPlannerTest {

    private static final int STACK = 99;

    private static RoomModel room() {
        RoomModel m = new RoomModel();
        m.setFloorPlan("0000\r0000\r0000\r0000\r");
        m.putFloor(new FloorFurni(STACK, StackTiles.SMALL, 3, 3, 0, 0));
        return m;
    }

    private static MovePlanner.PacketStep s(String n, Object... a) { return new MovePlanner.PacketStep(n, List.of(a)); }

    @Test
    void raisesEachFurniThroughTheStackTileAndPutsTheTileBack() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 1, 2, 0.5, 2));
        MovePlanner.Plan p = HeightPlanner.plan(m, Map.of(), Set.of(1), 25, STACK);

        assertNull(p.problem());
        assertEquals(List.of(
                s("MoveObject", STACK, 1, 2, 0),
                s("SetCustomStackingHeight", STACK, 75),
                s("MoveObject", 1, 1, 2, 2),
                s("MoveObject", STACK, 3, 3, 0),
                s("SetCustomStackingHeight", STACK, 0)), p.steps());
        assertEquals(0.75, p.floorTargets().get(1).z(), 1e-9);
    }

    @Test
    void stepsAreHundredthsSoOneHundredthWorks() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 1, 2, 1.0, 0));
        MovePlanner.Plan p = HeightPlanner.plan(m, Map.of(), Set.of(1), -1, STACK);
        assertEquals(s("SetCustomStackingHeight", STACK, 99), p.steps().get(1));
    }

    @Test
    void nothingMovesWhenAnyFurniWouldGoBelowTheFloor() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 1, 2, 1.0, 0));
        m.putFloor(new FloorFurni(2, 10, 2, 2, 0.1, 0));
        MovePlanner.Plan p = HeightPlanner.plan(m, Map.of(), Set.of(1, 2), -20, STACK);
        assertTrue(p.steps().isEmpty());
        assertNotNull(p.problem());
    }

    @Test
    void nothingMovesAboveTheMaximumHeight() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 1, 2, 39.9, 0));
        MovePlanner.Plan p = HeightPlanner.plan(m, Map.of(), Set.of(1), 20, STACK);
        assertTrue(p.steps().isEmpty());
        assertNotNull(p.problem());
    }

    @Test
    void withoutAStackTileItExplainsWhatIsMissing() {
        RoomModel m = new RoomModel();
        m.setFloorPlan("00\r00\r");
        m.putFloor(new FloorFurni(1, 10, 1, 1, 0, 0));
        MovePlanner.Plan p = HeightPlanner.plan(m, Map.of(), Set.of(1), 10, -1);
        assertTrue(p.steps().isEmpty());
        assertTrue(p.problem().contains("lajota"));
    }

    @Test
    void theStackTileItselfIsNeverMoved() {
        RoomModel m = room();
        MovePlanner.Plan p = HeightPlanner.plan(m, Map.of(), Set.of(STACK), 10, STACK);
        assertTrue(p.steps().isEmpty());
    }

    @Test
    void usesThePlannedHeightOfAPreviousPress() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 1, 2, 0.0, 0));
        MovePlanner.Plan p = HeightPlanner.plan(m, Map.of(1, new FloorFurni(1, 10, 1, 2, 0.5, 0)), Set.of(1), 10, STACK);
        assertEquals(s("SetCustomStackingHeight", STACK, 60), p.steps().get(1));
    }

    @Test
    void findsTheSmallestStackTileInTheRoom() {
        RoomModel m = new RoomModel();
        m.setFloorPlan("0000\r0000\r");
        m.putFloor(new FloorFurni(5, 11854, 0, 0, 0, 0));        // 4x4
        m.putFloor(new FloorFurni(6, StackTiles.SMALL, 3, 1, 0, 0));
        m.putFloor(new FloorFurni(7, 10, 2, 1, 0, 0));
        assertEquals(6, StackTiles.find(m));
        assertTrue(StackTiles.isStackTile(11855));
        assertFalse(StackTiles.isStackTile(10));
    }
}
