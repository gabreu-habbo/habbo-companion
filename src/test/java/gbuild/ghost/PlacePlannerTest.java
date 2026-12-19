package gbuild.ghost;

import gbuild.ghost.GhostValidator.Check;
import gbuild.ghost.GhostValidator.Result;
import gbuild.move.MovePlanner;
import gbuild.move.MovePlanner.PacketStep;
import gbuild.move.StackTiles;
import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PlacePlannerTest {

    static final int TILE = 100;

    static RoomModel room(boolean withTile) {
        RoomModel m = new RoomModel();
        m.setFloorPlan("0000\r0000\r0000\r0000\r");
        if (withTile) m.putFloor(new FloorFurni(TILE, StackTiles.SMALL, 0, 3, 0, 2));
        return m;
    }

    static final Result OK = new Result(Check.OK, ""), RED = new Result(Check.BLOCKED, "fora do piso");

    @Test
    void placesEachPieceThroughTheTileAndReturnsIt() {
        GhostBlock b = GhostBlock.of(List.of(new FloorFurni(1, 5, 0, 0, 0.0, 0), new FloorFurni(2, 5, 0, 0, 1.0, 4)))
                .translate(1, 1, 0).raise(5);
        MovePlanner.Plan p = PlacePlanner.plan(b, Map.of(1, OK, 2, OK), room(true), TILE);
        assertNull(p.problem());
        assertEquals(List.of(
                new PacketStep("MoveObject", List.of(TILE, 1, 1, 0)),
                new PacketStep("SetCustomStackingHeight", List.of(TILE, 5)),
                new PacketStep("MoveObject", List.of(1, 1, 1, 0)),
                new PacketStep("MoveObject", List.of(TILE, 1, 1, 0)),
                new PacketStep("SetCustomStackingHeight", List.of(TILE, 105)),
                new PacketStep("MoveObject", List.of(2, 1, 1, 4)),
                new PacketStep("MoveObject", List.of(TILE, 0, 3, 2)),
                new PacketStep("SetCustomStackingHeight", List.of(TILE, 0))), p.steps());
        assertEquals(new FloorFurni(2, 5, 1, 1, 1.05, 4), p.floorTargets().get(2));
    }

    @Test
    void blockedPiecesAreCutAndListed() {
        GhostBlock b = GhostBlock.of(List.of(new FloorFurni(1, 5, 0, 0, 0, 0), new FloorFurni(2, 5, 1, 0, 0, 0)))
                .translate(0, 1, 0);
        Map<Integer, Result> checks = Map.of(1, OK, 2, RED);
        MovePlanner.Plan p = PlacePlanner.plan(b, checks, room(true), TILE);
        assertEquals(Map.of(1, new FloorFurni(1, 5, 0, 1, 0, 0)), p.floorTargets());
        assertTrue(p.steps().stream().noneMatch(s -> s.args().get(0).equals(2)));
        assertEquals(List.of(2), PlacePlanner.cut(checks));
    }

    @Test
    void noTileIsAProblem() {
        GhostBlock b = GhostBlock.of(List.of(new FloorFurni(1, 5, 0, 0, 0, 0))).translate(1, 0, 0);
        MovePlanner.Plan p = PlacePlanner.plan(b, Map.of(1, OK), room(false), -1);
        assertEquals("Para alocar é preciso uma lajota no quarto (ou escolha uma).", p.problem());
        assertTrue(p.steps().isEmpty());
    }

    @Test
    void backToFrontOneStackAtATimeBottomFirst() {
        GhostBlock b = GhostBlock.of(List.of(
                new FloorFurni(1, 5, 2, 2, 1.0, 0),
                new FloorFurni(2, 5, 2, 2, 0.0, 0),
                new FloorFurni(3, 5, 0, 0, 1.0, 0)));
        MovePlanner.Plan p = PlacePlanner.plan(b, Map.of(1, OK, 2, OK, 3, OK), room(true), TILE);
        List<Object> furniOrder = p.steps().stream().filter(s -> s.name().equals("MoveObject"))
                .map(s -> s.args().get(0)).filter(id -> !id.equals(TILE)).toList();
        assertEquals(List.of(3, 2, 1), furniOrder);
    }

    @Test
    void placesOneWholeStackBeforeTheNext() {
        GhostBlock b = GhostBlock.of(List.of(
                new FloorFurni(1, 5, 0, 0, 0.0, 0), new FloorFurni(2, 5, 1, 0, 0.0, 0),
                new FloorFurni(3, 5, 0, 0, 1.0, 0), new FloorFurni(4, 5, 1, 0, 1.0, 0),
                new FloorFurni(5, 5, 0, 0, 2.0, 0)));
        Map<Integer, Result> ok = Map.of(1, OK, 2, OK, 3, OK, 4, OK, 5, OK);
        MovePlanner.Plan p = PlacePlanner.plan(b, ok, room(true), TILE);
        List<Object> furni = p.steps().stream().filter(s -> s.name().equals("MoveObject"))
                .map(s -> s.args().get(0)).filter(id -> !id.equals(TILE)).toList();
        assertEquals(List.of(1, 3, 5, 2, 4), furni);
    }

    @Test
    void theOneByTwoTileTurnsToLieUnderAPieceThatRunsAlongY() {
        RoomModel m = new RoomModel();
        m.setFloorPlan("0000\r0000\r0000\r0000\r");
        m.putFloor(new FloorFurni(TILE, 4930, 0, 3, 0, 0));               // the 1x2 tile, 2 along x at rotation 0
        // a 2x1 furni facing 2 covers 1 along x and 2 along y: the tile must turn (rotation 2) to cover both squares
        GhostBlock b = GhostBlock.of(List.of(new FloorFurni(1, 77, 2, 1, 0.0, 2))).raise(30);
        java.util.function.IntFunction<int[]> dims = t -> t == 77 ? new int[]{2, 1} : new int[]{1, 1};
        MovePlanner.Plan p = PlacePlanner.plan(b, Map.of(1, OK), m, TILE, dims);
        assertEquals(new PacketStep("MoveObject", List.of(TILE, 2, 1, 2)), p.steps().get(0));
        // facing 0 it runs along x: no turn
        GhostBlock flat = GhostBlock.of(List.of(new FloorFurni(1, 77, 2, 1, 0.0, 0))).raise(30);
        assertEquals(new PacketStep("MoveObject", List.of(TILE, 2, 1, 0)),
                PlacePlanner.plan(flat, Map.of(1, OK), m, TILE, dims).steps().get(0));
    }

    @Test
    void aBiggerTileStaysWhollyOnTheFloorNextToAWall() {
        RoomModel m = new RoomModel();
        m.setFloorPlan("0000\r0000\r0000\r0000\r");
        m.putFloor(new FloorFurni(TILE, 4931, 0, 0, 0, 0));                // the 2x2 tile
        // a 1x1 piece on the last column: the tile's corner there would leave half of it off the floor
        GhostBlock b = GhostBlock.of(List.of(new FloorFurni(1, 5, 3, 1, 0.0, 0)));
        MovePlanner.Plan p = PlacePlanner.plan(b, Map.of(1, OK), m, TILE);
        assertEquals(new PacketStep("MoveObject", List.of(TILE, 2, 1, 0)), p.steps().get(0));
        assertEquals(new PacketStep("MoveObject", List.of(1, 3, 1, 0)), p.steps().get(2), "the furni still goes to its square");
        // the door square never takes the tile
        m.setDoor(2, 2, 2);
        assertEquals(new PacketStep("MoveObject", List.of(TILE, 2, 0, 0)), PlacePlanner.plan(b, Map.of(1, OK), m, TILE).steps().get(0));
    }

    @Test
    void inTheMiddleTheTileCornerIsTheFurniSquare() {
        RoomModel m = new RoomModel();
        m.setFloorPlan("0000\r0000\r0000\r0000\r");
        m.putFloor(new FloorFurni(TILE, 4931, 0, 0, 0, 0));
        GhostBlock b = GhostBlock.of(List.of(new FloorFurni(1, 5, 1, 1, 0.0, 0)));
        assertEquals(new PacketStep("MoveObject", List.of(TILE, 1, 1, 0)), PlacePlanner.plan(b, Map.of(1, OK), m, TILE).steps().get(0));
    }
}
