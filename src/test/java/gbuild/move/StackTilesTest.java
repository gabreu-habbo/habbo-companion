package gbuild.move;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StackTilesTest {

    @AfterEach
    void forget() { StackTiles.setFurniData(null, null); }

    @Test
    void anyStackTileIsKnownByItsClassNameAndSizeFromTheFurnidata() {
        StackTiles.setFurniData(t -> switch (t) {
            case 9001 -> "tile_stackmagic3x3";
            case 9002 -> "tile_stackmagic2*4";          // a coloured one
            case 5 -> "chair";
            default -> null;
        }, t -> t == 9001 ? new int[]{3, 3} : new int[]{2, 2});
        assertTrue(StackTiles.isStackTile(9001));
        assertArrayEquals(new int[]{3, 3}, StackTiles.dims(9001));
        assertEquals("3x3", StackTiles.label(9001));
        assertTrue(StackTiles.isStackTile(9002));
        assertFalse(StackTiles.isStackTile(5));
        assertTrue(StackTiles.isStackTile(StackTiles.SMALL), "the known ids still count");
    }

    @Test
    void withoutFurnidataOnlyTheKnownIdsCount() {
        assertFalse(StackTiles.isStackTile(9001));
        assertArrayEquals(new int[]{0, 0}, StackTiles.dims(9001));
        assertArrayEquals(new int[]{2, 2}, StackTiles.dims(4931));
    }
}
