package gbuild.ghost;

import gbuild.move.StackTiles;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FootprintTest {

    @Test
    void oneByOneIsItsTile() {
        Footprint f = Footprint.of(3, 4, 0, new int[]{1, 1});
        assertEquals(1, f.tiles().size());
        assertArrayEquals(new int[]{3, 4}, f.tiles().get(0));
    }

    @Test
    void twoByOneFacingEastSwaps() {
        Footprint f = Footprint.of(3, 4, 2, new int[]{2, 1});
        assertEquals(1, f.w());
        assertEquals(2, f.h());
        List<int[]> t = f.tiles();
        assertArrayEquals(new int[]{3, 4}, t.get(0));
        assertArrayEquals(new int[]{3, 5}, t.get(1));
        assertTrue(f.contains(3, 5));
        assertFalse(f.contains(4, 4));
    }

    @Test
    void facingNorthKeeps() {
        Footprint f = Footprint.of(3, 4, 0, new int[]{2, 1});
        assertEquals(2, f.w());
        assertEquals(1, f.h());
    }

    @Test
    void facingWestSwapsToo() {
        assertEquals(2, Footprint.of(0, 0, 6, new int[]{2, 1}).h());
    }

    @Test
    void unknownSizesAreOneByOne() {
        assertArrayEquals(new int[]{1, 1}, FurniSizes.ones().dims(123));
    }

    @Test
    void stackTileSizes() {
        assertEquals(8, StackTiles.size(11855));
        assertEquals(1, StackTiles.size(StackTiles.SMALL));
        assertEquals(0, StackTiles.size(42));
    }

    @Test
    void automaticTileIsTheSmallestThatFits() {
        gbuild.room.RoomModel m = new gbuild.room.RoomModel();
        m.putFloor(new gbuild.room.FloorFurni(1, StackTiles.SMALL, 0, 0, 0, 0));
        m.putFloor(new gbuild.room.FloorFurni(2, 11855, 0, 0, 0, 0));
        m.putFloor(new gbuild.room.FloorFurni(3, 4931, 0, 0, 0, 0));
        assertEquals(1, StackTiles.find(m, 1));
        assertEquals(3, StackTiles.find(m, 2));
        assertEquals(2, StackTiles.find(m, 5));
        assertEquals(2, StackTiles.find(m, 20), "none fits: the biggest");
    }

    @Test
    void stackTilesHaveRealWidthAndLength() {
        assertArrayEquals(new int[]{2, 1}, StackTiles.dims(4930));
        assertArrayEquals(new int[]{2, 2}, StackTiles.dims(4931));
        assertArrayEquals(new int[]{0, 0}, StackTiles.dims(42));
    }

    @Test
    void automaticTileCoversBothSidesAndSkipsExcluded() {
        gbuild.room.RoomModel m = new gbuild.room.RoomModel();
        m.putFloor(new gbuild.room.FloorFurni(1, StackTiles.SMALL, 0, 0, 0, 0));
        m.putFloor(new gbuild.room.FloorFurni(2, 4930, 0, 0, 0, 0));
        m.putFloor(new gbuild.room.FloorFurni(3, 4931, 0, 0, 0, 0));
        assertEquals(2, StackTiles.find(m, 2, 1, java.util.Set.of()));
        assertEquals(3, StackTiles.find(m, 1, 2, java.util.Set.of()), "a 2x1 tile does not cover a 1x2 piece");
        assertEquals(2, StackTiles.find(m, 1, 2, java.util.Set.of(3)), "excluded: the biggest of the rest");
    }
}
