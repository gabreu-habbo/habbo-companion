package gbuild.ghost;

import gbuild.room.FloorFurni;
import gbuild.selection.GhostPackets;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GhostBlockTest {

    static final FurniSizes SIZES = t -> t == 7 ? new int[]{2, 1} : new int[]{1, 1};
    static final GhostBlock.FloorLevels FLAT = (x, y) -> 0;

    static GhostBlock two() {
        return GhostBlock.of(List.of(new FloorFurni(1, 5, 1, 1, 0.0, 0), new FloorFurni(2, 5, 2, 1, 1.5, 2)));
    }

    @Test
    void ofKeepsPiecesAndIsAtStart() {
        GhostBlock b = two();
        assertEquals(List.of(new GhostPiece(1, 5, 1, 1, 0.0, 0), new GhostPiece(2, 5, 2, 1, 1.5, 2)), b.pieces());
        assertTrue(b.atStart());
        assertEquals(GhostPackets.ghostId(2), b.pieces().get(1).ghostId());
        assertEquals(2, b.byGhostId(GhostPackets.ghostId(2)).orElseThrow().realId());
    }

    @Test
    void translateMovesAllPiecesKeepingRelativeHeights() {
        GhostBlock b = two().translate(3, -1, 0);
        assertEquals(List.of(new GhostPiece(1, 5, 4, 0, 0.0, 0), new GhostPiece(2, 5, 5, 0, 1.5, 2)), b.pieces());
        assertFalse(b.atStart());
    }

    @Test
    void raiseAddsHundredthsToAll() {
        GhostBlock b = two().raise(5);
        assertEquals(0.05, b.pieces().get(0).z(), 1e-9);
        assertEquals(1.55, b.pieces().get(1).z(), 1e-9);
        assertEquals(two().pieces(), b.raise(-5).pieces());
    }

    @Test
    void fourClockwiseRotationsReturnToStart() {
        GhostBlock b = GhostBlock.of(List.of(
                new FloorFurni(1, 5, 1, 1, 0.0, 0),
                new FloorFurni(2, 7, 3, 2, 0.5, 0),
                new FloorFurni(3, 7, 2, 4, 1.0, 2)));
        GhostBlock r = b.rotate(true, SIZES).rotate(true, SIZES).rotate(true, SIZES).rotate(true, SIZES);
        assertEquals(b.pieces(), r.pieces());
        assertTrue(r.atStart());
        assertEquals(b.pieces(), b.rotate(true, SIZES).rotate(false, SIZES).pieces());
    }

    @Test
    void clockwiseRotationTurnsEastIntoSouth() {
        // pivot of tiles x 0..2, y 0..0 is (1,0); piece 3 sits at pivot+(1,0)
        GhostBlock b = GhostBlock.of(List.of(new FloorFurni(1, 5, 0, 0, 0, 0), new FloorFurni(3, 5, 2, 0, 0, 0)));
        GhostPiece p = b.rotate(true, SIZES).pieces().get(1);
        assertEquals(1, p.x());
        assertEquals(1, p.y());
        assertEquals(2, p.dir());
    }

    @Test
    void rotatedLongPieceKeepsItsTiles() {
        // a 2x1 piece facing 0 covers (2,0),(3,0); rotated around pivot (2,0) it covers (2,0),(2,1) facing 2
        GhostBlock b = GhostBlock.of(List.of(new FloorFurni(1, 5, 1, 0, 0, 0), new FloorFurni(2, 7, 2, 0, 0, 0),
                new FloorFurni(4, 5, 3, 0, 0, 0)));
        GhostPiece p = b.rotate(true, SIZES).pieces().get(1);
        assertEquals(new GhostPiece(2, 7, 2, 0, 0, 2), p);
    }

    @Test
    void dragOfSecondPieceMovesWholeBlock() {
        GhostBlock b = two().fromClientMove(GhostPackets.ghostId(2), 4, 1, 2, FLAT, false, SIZES);
        assertEquals(two().translate(2, 0, 0).pieces(), b.pieces());
    }

    @Test
    void clientRotateRotatesBlock() {
        GhostBlock b = two().fromClientMove(GhostPackets.ghostId(1), 1, 1, 2, FLAT, false, SIZES);
        assertEquals(two().rotate(true, SIZES).pieces(), b.pieces());
    }

    @Test
    void followFloorAddsLevelDifference() {
        GhostBlock.FloorLevels steps = (x, y) -> x >= 3 ? 2 : 0;
        GhostBlock up = two().fromClientMove(GhostPackets.ghostId(1), 3, 1, 0, steps, true, SIZES);
        assertEquals(2.0, up.pieces().get(0).z(), 1e-9);
        assertEquals(3.5, up.pieces().get(1).z(), 1e-9);
        GhostBlock same = two().fromClientMove(GhostPackets.ghostId(1), 3, 1, 0, steps, false, SIZES);
        assertEquals(0.0, same.pieces().get(0).z(), 1e-9);
        assertEquals(2.0, GhostBlock.floorDelta(steps, 1, 1, 3, 1), 1e-9);
        assertEquals(0.0, GhostBlock.floorDelta((x, y) -> -1, 1, 1, 3, 1), 1e-9, "unknown tiles count as level 0");
    }

    @Test
    void unknownGhostIdChangesNothing() {
        assertEquals(two().pieces(), two().fromClientMove(123, 9, 9, 0, FLAT, false, SIZES).pieces());
    }

    @Test
    void atStartAgainAfterMovingBack() {
        assertTrue(two().translate(1, 1, 0).raise(3).translate(-1, -1, 0).raise(-3).atStart());
    }

    /** Type 7 (2x1) is drawn only facing 2 and 4. */
    static final FurniTurns TWO_WAYS = (type, wanted) -> type == 7 ? FurniTurns.pick(java.util.Set.of(2, 4), wanted) : wanted;

    @Test
    void aTwoWayFurniTurnsOnlyToItsOwnDirections() {
        GhostBlock b = GhostBlock.of(List.of(new FloorFurni(2, 7, 2, 0, 0, 2)));
        GhostBlock r1 = b.rotate(true, SIZES, TWO_WAYS), r2 = r1.rotate(true, SIZES, TWO_WAYS);
        assertEquals(4, r1.pieces().get(0).dir());
        assertEquals(2, r2.pieces().get(0).dir());          // asked 6: same shape as 2
        assertEquals(2, r2.quarterTurns());
        GhostBlock back = r2.rotate(true, SIZES, TWO_WAYS).rotate(true, SIZES, TWO_WAYS);
        assertEquals(b.pieces(), back.pieces());
        assertEquals(0, back.quarterTurns());
    }

    @Test
    void quarterTurnsSurviveMovesAndCountBothWays() {
        GhostBlock b = two().rotate(true, SIZES).rotate(true, SIZES).rotate(false, SIZES).translate(1, 1, 0).raise(5);
        assertEquals(1, b.quarterTurns());
        assertEquals(3, two().rotate(false, SIZES).quarterTurns());
    }

    @Test
    void pickPrefersTheSameShape() {
        assertEquals(2, FurniTurns.pick(java.util.Set.of(2, 4), 6));
        assertEquals(4, FurniTurns.pick(java.util.Set.of(2, 4), 0));
        assertEquals(4, FurniTurns.pick(java.util.Set.of(0, 2, 4, 6), 4));
        assertEquals(0, FurniTurns.pick(java.util.Set.of(0), 2));
        assertEquals(5, FurniTurns.pick(java.util.Set.of(), 5));
    }

    @Test
    void mirrorLeftRightFlipsSpotsAndFacingAcrossTheBlock() {
        // a 2x1 furni (type 7) on (0,0)-(1,0) facing north, a 1x1 on (3,0) facing east; pivot x = 1
        GhostBlock b = GhostBlock.of(List.of(new FloorFurni(1, 7, 0, 0, 0.0, 0), new FloorFurni(2, 5, 3, 0, 1.0, 2)));
        GhostBlock m = b.mirror(true, SIZES, FurniTurns.any());
        assertEquals(new GhostPiece(1, 7, 1, 0, 0.0, 0), m.pieces().get(0));
        assertEquals(new GhostPiece(2, 5, -1, 0, 1.0, 6), m.pieces().get(1));
        assertTrue(m.mirrored());
        assertEquals(b.pieces(), m.mirror(true, SIZES, FurniTurns.any()).pieces(), "twice is back to the start");
    }

    @Test
    void mirrorFrontBackFlipsNorthAndSouth() {
        GhostBlock b = GhostBlock.of(List.of(new FloorFurni(1, 5, 0, 0, 0.0, 0), new FloorFurni(2, 5, 0, 2, 0.0, 3)));
        GhostBlock m = b.mirror(false, SIZES, FurniTurns.any());
        assertEquals(new GhostPiece(1, 5, 0, 2, 0.0, 4), m.pieces().get(0));
        assertEquals(new GhostPiece(2, 5, 0, 0, 0.0, 1), m.pieces().get(1));
    }

    @Test
    void turningAMirroredBlockStaysExact() {
        GhostBlock b = GhostBlock.of(List.of(new FloorFurni(1, 7, 0, 0, 0.0, 0), new FloorFurni(2, 5, 3, 1, 0.0, 2)));
        GhostBlock m = b.mirror(true, SIZES, FurniTurns.any());
        GhostBlock r = m.rotate(true, SIZES).rotate(true, SIZES).rotate(true, SIZES).rotate(true, SIZES);
        assertEquals(m.pieces(), r.pieces());
        assertEquals(new int[]{-1, 2}[0], m.mapOffset(1, 2)[0]);
        assertEquals(6, m.mapDir(2));
    }
}
