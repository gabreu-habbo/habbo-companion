package gbuild.ghost;

import gbuild.ghost.GhostValidator.Check;
import gbuild.move.StackTiles;
import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GhostValidatorTest {

    static final FurniSizes SIZES = t -> t == 7 ? new int[]{2, 1} : new int[]{1, 1};
    static final int TILE = 100;

    /** 6x4 room, a hole at (5,3), floor level 1 at x=4; a 1x1 stack tile in the corner. */
    static RoomModel room() {
        RoomModel m = new RoomModel();
        m.setFloorPlan("000010\r000010\r000010\r00001x\r");
        m.putFloor(new FloorFurni(TILE, StackTiles.SMALL, 0, 3, 0, 0));
        return m;
    }

    static GhostBlock block(RoomModel m, FloorFurni... f) {
        for (FloorFurni x : f) { m.putFloor(x); m.putSizeZ(x.id(), 1.0); }
        return GhostBlock.of(List.of(f));
    }

    static Map<Integer, GhostValidator.Result> check(GhostBlock b, RoomModel m) {
        Set<Integer> ignore = new java.util.HashSet<>(Set.of(TILE));
        for (GhostPiece p : b.pieces()) ignore.add(p.realId());
        return GhostValidator.check(b, m, SIZES, ignore, TILE);
    }

    @Test
    void everythingOkAtStart() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(9, 5, 1, 1, 0, 0)); // other furni on the same tile: ignored at start
        GhostBlock b = block(m, new FloorFurni(1, 5, 1, 1, 0, 0));
        assertEquals(Check.OK, check(b, m).get(1).check());
    }

    @Test
    void offTheFloorIsBlocked() {
        RoomModel m = room();
        GhostBlock b = block(m, new FloorFurni(1, 5, 1, 3, 1.0, 0)).translate(4, 0, 0);
        GhostValidator.Result r = check(b, m).get(1);
        assertEquals(Check.BLOCKED, r.check());
        assertEquals("fora do piso", r.why());
    }

    @Test
    void longPiecePartlyOffTheFloorIsBlocked() {
        RoomModel m = room();
        GhostBlock b = block(m, new FloorFurni(1, 7, 0, 0, 0, 0)).translate(0, 7, 0);
        assertEquals(Check.BLOCKED, check(b, m).get(1).check());
    }

    @Test
    void belowFloorIsBlocked() {
        RoomModel m = room();
        GhostBlock b = block(m, new FloorFurni(1, 5, 1, 1, 0.5, 0)).translate(3, 0, 0);
        GhostValidator.Result r = check(b, m).get(1);
        assertEquals(Check.BLOCKED, r.check());
        assertEquals("abaixo do chão", r.why());
    }

    @Test
    void aboveMaxIsBlocked() {
        RoomModel m = room();
        GhostBlock b = block(m, new FloorFurni(1, 5, 1, 1, 0, 0)).raise(4001);
        assertEquals("passa da altura máxima", check(b, m).get(1).why());
    }

    @Test
    void insideAnotherFurniIsOverlap() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(9, 5, 2, 1, 0, 0));
        m.putSizeZ(9, 1.0);
        GhostBlock b = block(m, new FloorFurni(1, 5, 1, 1, 0.5, 0)).translate(1, 0, 0);
        GhostValidator.Result r = check(b, m).get(1);
        assertEquals(Check.OVERLAP, r.check());
        assertEquals("sobreposto a 9", r.why());
    }

    @Test
    void onTopOfAnotherFurniIsOk() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(9, 5, 2, 1, 0, 0));
        m.putSizeZ(9, 1.0);
        GhostBlock b = block(m, new FloorFurni(1, 5, 1, 1, 1.0, 0)).translate(1, 0, 0);
        assertEquals(Check.OK, check(b, m).get(1).check());
    }

    @Test
    void longOtherFurniCountsOnAllItsTiles() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(9, 7, 2, 1, 0, 0)); // covers (2,1),(3,1)
        m.putSizeZ(9, 1.0);
        GhostBlock b = block(m, new FloorFurni(1, 5, 1, 1, 0, 0)).translate(2, 0, 0);
        assertEquals(Check.OVERLAP, check(b, m).get(1).check());
    }

    @Test
    void selectedFurniNeverCountAsOverlap() {
        RoomModel m = room();
        GhostBlock b = block(m, new FloorFurni(1, 5, 1, 1, 0, 0), new FloorFurni(2, 5, 2, 1, 0, 0)).translate(1, 0, 0);
        assertEquals(Check.OK, check(b, m).get(1).check());
    }

    @Test
    void bigPieceOnSmallTileOverHigherTileIsBlocked() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(9, 5, 3, 0, 0, 0));
        m.putSizeZ(9, 2.0);
        // a 2x1 piece at (2,0) z 1.0: its second tile (3,0) has a furni up to 2.0, the 1x1 stack tile only covers (2,0)
        GhostBlock b = block(m, new FloorFurni(1, 7, 2, 1, 1.0, 0)).translate(0, -1, 0);
        GhostValidator.Result r = check(b, m).get(1);
        assertEquals(Check.BLOCKED, r.check());
    }

    @Test
    void flatFurniLikeRugsAndStackTilesAreNotAnOverlap() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(9, 5, 2, 1, 0, 0));
        m.putSizeZ(9, 0.0);
        GhostBlock b = block(m, new FloorFurni(1, 5, 1, 1, 0, 0)).translate(1, 0, 0);
        assertEquals(Check.OK, check(b, m).get(1).check());
    }

    @Test
    void tooHighSaysTheTileIsTooSmall() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(9, 5, 3, 0, 0, 0));
        m.putSizeZ(9, 2.0);
        GhostBlock b = block(m, new FloorFurni(1, 7, 2, 1, 1.0, 0)).translate(0, -1, 0);
        assertEquals("ficaria mais alto: lajota pequena para este mobi", check(b, m).get(1).why());
    }

    @Test
    void twoByOneTileDoesNotCoverALongPieceFacingEast() {
        RoomModel m = room();
        m.putFloor(new FloorFurni(101, 4930, 5, 0, 0, 0));
        m.putFloor(new FloorFurni(9, 5, 2, 1, 0, 0));
        m.putSizeZ(9, 2.0);
        // piece type 7 is 2x1; facing 2 it covers (2,0),(2,1); the 2x1 tile at rot 0 covers (2,0),(3,0) only
        GhostBlock b = block(m, new FloorFurni(1, 7, 2, 2, 1.0, 2)).translate(0, -2, 0);
        java.util.Set<Integer> ignore = new java.util.HashSet<>(java.util.Set.of(101, 1));
        assertEquals(GhostValidator.TOO_HIGH, GhostValidator.check(b, m, SIZES, ignore, 101).get(1).why());
    }
}
