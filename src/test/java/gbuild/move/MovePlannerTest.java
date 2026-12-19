package gbuild.move;

import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;
import gbuild.room.WallFurni;
import gbuild.room.WallLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MovePlannerTest {

    private static RoomModel room() {
        RoomModel m = new RoomModel();
        m.setFloorPlan("0000\r0000\r0000\r000x\r");
        return m;
    }

    @Test
    void movesEachSelectedFurniBottomFirstKeepingRotation() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 1, 1, 1.0, 2));
        m.putFloor(new FloorFurni(2, 10, 1, 1, 0.0, 4));
        MovePlanner.Plan p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(1, 2), Set.of(), Direction.DOWN_RIGHT, 1, -1);

        assertNull(p.problem());
        assertEquals(List.of(
                new MovePlanner.PacketStep("MoveObject", List.of(2, 2, 1, 4)),
                new MovePlanner.PacketStep("MoveObject", List.of(1, 2, 1, 2))), p.steps());
        assertEquals(new FloorFurni(1, 10, 2, 1, 1.0, 2), p.floorTargets().get(1));
    }

    @Test
    void groupStopsWhenAnyFurniWouldLeaveTheRoom() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 3, 2, 0, 0));
        m.putFloor(new FloorFurni(2, 10, 0, 0, 0, 0));
        MovePlanner.Plan p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(1, 2), Set.of(), Direction.DOWN, 1, -1);

        assertNotNull(p.problem());
        assertTrue(p.steps().isEmpty(), "the group keeps its shape: nothing moves");
    }

    @Test
    void stackTileKeepsHeight() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 1, 1, 2.5, 0));
        m.putFloor(new FloorFurni(99, 20, 0, 0, 0, 0));      // the stack tile
        MovePlanner.Plan p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(1), Set.of(), Direction.UP_RIGHT, 3, 99);

        assertNotNull(p.problem(), "y = 1 - 3 is outside");
        p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(1), Set.of(), Direction.UP_RIGHT, 1, 99);
        assertEquals(List.of(
                new MovePlanner.PacketStep("MoveObject", List.of(99, 1, 0, 0)),
                new MovePlanner.PacketStep("SetCustomStackingHeight", List.of(99, 250)),
                new MovePlanner.PacketStep("MoveObject", List.of(1, 1, 0, 0)),
                new MovePlanner.PacketStep("MoveObject", List.of(99, 0, 0, 0)),          // the tile goes back
                new MovePlanner.PacketStep("SetCustomStackingHeight", List.of(99, 0))), p.steps());
    }

    @Test
    void stackTileInSelectionIsNotMoved() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(99, 20, 0, 0, 0, 0));
        MovePlanner.Plan p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(99), Set.of(), Direction.RIGHT, 1, 99);
        assertTrue(p.steps().isEmpty());
    }

    @Test
    void plannedPositionsWinOverTheRoomForFastRepeatedPresses() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 0, 0, 0, 0));
        Map<Integer, FloorFurni> planned = Map.of(1, new FloorFurni(1, 10, 1, 0, 0, 0));
        MovePlanner.Plan p = MovePlanner.plan(m, planned, Map.of(), Set.of(1), Set.of(), Direction.DOWN_RIGHT, 1, -1);
        assertEquals(new MovePlanner.PacketStep("MoveObject", List.of(1, 2, 0, 0)), p.steps().get(0));
    }

    @Test
    void wallItemsMoveInScreenPixels() {
        RoomModel m = room();
        m.putWall(new WallFurni(5, 30, WallLocation.parse(":w=0,1 l=10,20 l")));
        MovePlanner.Plan p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(), Set.of(5), Direction.DOWN_RIGHT, 3, -1);
        assertEquals(List.of(new MovePlanner.PacketStep("MoveWallItem", List.of(5, ":w=0,1 l=13,23 l"))), p.steps());
        p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(), Set.of(5), Direction.UP, 1, -1);
        assertEquals(List.of(new MovePlanner.PacketStep("MoveWallItem", List.of(5, ":w=0,1 l=10,19 l"))), p.steps());
    }

    @Test
    void withoutPassThroughAnotherFurniInTheWayStopsTheWholeGroup() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 0, 0, 0, 0));
        m.putFloor(new FloorFurni(2, 10, 0, 1, 0, 0));
        m.putFloor(new FloorFurni(3, 10, 1, 1, 0, 0));       // not selected, in the way of furni 2
        MovePlanner.Plan p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(1, 2), Set.of(), Direction.DOWN_RIGHT, 1,
                -1, false, false);
        assertTrue(p.steps().isEmpty());
        assertTrue(p.problem().contains("caminho"));
    }

    @Test
    void selectedFurniDoNotBlockEachOther() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 0, 0, 0, 0));
        m.putFloor(new FloorFurni(2, 10, 1, 0, 0, 0));       // furni 1 moves onto 2's tile while 2 moves on
        MovePlanner.Plan p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(1, 2), Set.of(), Direction.DOWN_RIGHT, 1,
                -1, false, false);
        assertNull(p.problem());
    }

    @Test
    void passThroughLetsItMoveOntoOtherFurni() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 0, 0, 0, 0));
        m.putFloor(new FloorFurni(3, 10, 1, 0, 0, 0));
        MovePlanner.Plan p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(1), Set.of(), Direction.DOWN_RIGHT, 1,
                -1, false, true);
        assertNull(p.problem());
    }

    @Test
    void keepHeightWithoutAStackTileMovesNothingAndSaysWhy() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 0, 0, 1.5, 0));
        MovePlanner.Plan p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(1), Set.of(), Direction.DOWN_RIGHT, 1,
                -1, true, true);
        assertTrue(p.steps().isEmpty());
        assertTrue(p.problem().contains("lajota"));
    }

    @Test
    void keepHeightOffMovesPlainlyEvenWithATileInTheRoom() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 0, 0, 1.5, 0));
        m.putFloor(new FloorFurni(99, 20, 3, 0, 0, 0));
        MovePlanner.Plan p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(1), Set.of(), Direction.DOWN_RIGHT, 1,
                99, false, true);
        assertEquals(List.of(new MovePlanner.PacketStep("MoveObject", List.of(1, 1, 0, 0))), p.steps());
    }

    @Test
    void aRowMovesFrontFirstSoNoneLandsOnTheNextOne() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 0, 0, 0, 0));
        m.putFloor(new FloorFurni(2, 10, 1, 0, 0, 0));
        m.putFloor(new FloorFurni(3, 10, 2, 0, 0, 0));
        MovePlanner.Plan p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(1, 2, 3), Set.of(), Direction.DOWN_RIGHT, 1,
                -1, false, false);
        assertEquals(List.of(3, 2, 1), p.steps().stream().map(st -> st.args().get(0)).toList());

        p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(1, 2, 3), Set.of(), Direction.UP_LEFT, 1, -1, false, true);
        assertNotNull(p.problem(), "x = -1 is outside");
        m.putFloor(new FloorFurni(1, 10, 1, 1, 0, 0));
        m.putFloor(new FloorFurni(2, 10, 2, 1, 0, 0));
        m.putFloor(new FloorFurni(3, 10, 3, 1, 0, 0));
        p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(1, 2, 3), Set.of(), Direction.UP_LEFT, 1, -1, false, false);
        assertEquals(List.of(1, 2, 3), p.steps().stream().map(st -> st.args().get(0)).toList());
    }

    @Test
    void aStackOnOneTileMovesBottomFirstSoTheTopLandsBackOnIt() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 1, 1, 1.0, 0));
        m.putFloor(new FloorFurni(2, 10, 1, 1, 0.0, 0));
        m.putFloor(new FloorFurni(3, 10, 2, 1, 0.0, 0));      // further along the move, goes first
        MovePlanner.Plan p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(1, 2, 3), Set.of(), Direction.DOWN, 1,
                -1, false, false);
        assertEquals(List.of(3, 2, 1), p.steps().stream().map(st -> st.args().get(0)).toList());
    }

    @Test
    void stacksSideBySideMoveOneWholeStackThenTheNext() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(1, 10, 1, 0, 0.0, 0));
        m.putFloor(new FloorFurni(2, 10, 1, 1, 0.0, 0));
        m.putFloor(new FloorFurni(3, 10, 1, 0, 1.0, 0));
        m.putFloor(new FloorFurni(4, 10, 1, 1, 1.0, 0));
        MovePlanner.Plan p = MovePlanner.plan(m, Map.of(), Map.of(), Set.of(1, 2, 3, 4), Set.of(), Direction.DOWN_RIGHT, 1,
                -1, false, true);
        assertEquals(List.of(1, 3, 2, 4), p.steps().stream().map(st -> st.args().get(0)).toList());
    }
}
