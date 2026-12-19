package extension.tools;

import extension.tools.importutils.StackTileInfo;
import extension.tools.importutils.StackTileUtils;
import gearth.extensions.parsers.HPoint;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StackTileDropTest {

    @Test
    void theStackTileNeverCoversTheReservedSpot() {
        FakePresetHost h = new FakePresetHost();
        h.furniData = RoomFixture.furnidata("tile_stackmagic2");
        RoomFixture.load(h, 20, 20);
        List<StackTileInfo> tiles = new ArrayList<>(List.of(new StackTileInfo(9, new HPoint(0, 0), 0, 2)));

        StackTileInfo free = StackTileUtils.findBestDropLocation(5, 5, tiles, h.floor);
        assertEquals(5, free.getLocation().getX());
        assertEquals(5, free.getLocation().getY());

        StackTileInfo avoided = StackTileUtils.findBestDropLocation(5, 5, tiles, h.floor, new HPoint(6, 6));
        HPoint at = avoided.getLocation();
        boolean covers = 6 >= at.getX() && 6 < at.getX() + 2 && 6 >= at.getY() && 6 < at.getY() + 2;
        assertFalse(covers, "stack tile at " + at.getX() + "," + at.getY() + " covers the reserved spot");
    }

    @Test
    void aOneByTwoTileLiesAlongALongFurni() {
        FakePresetHost h = new FakePresetHost();
        h.furniData = RoomFixture.furnidata("tile_stackmagic");
        RoomFixture.load(h, 20, 20);
        List<StackTileInfo> tiles = new ArrayList<>(List.of(new StackTileInfo(9, new HPoint(0, 0), 0, -1)));

        StackTileInfo down = StackTileUtils.findBestDropLocation(5, 5, 1, 2, tiles, h.floor, null);
        assertEquals(List.of(5, 5), List.of(down.getLocation().getX(), down.getLocation().getY()));
        assertEquals(2, down.getRotation(), "lies along y, under both squares of the furni");

        StackTileInfo across = StackTileUtils.findBestDropLocation(5, 5, 2, 1, tiles, h.floor, null);
        assertEquals(List.of(5, 5), List.of(across.getLocation().getX(), across.getLocation().getY()));
        assertEquals(0, across.getRotation());
    }

    @Test
    void aSquareTileCoversTheWholeFurniWhenItFits() {
        FakePresetHost h = new FakePresetHost();
        h.furniData = RoomFixture.furnidata("tile_stackmagic2");
        RoomFixture.load(h, 20, 20);
        List<StackTileInfo> tiles = new ArrayList<>(List.of(new StackTileInfo(9, new HPoint(0, 0), 0, 3)));
        // the squares next to the furni are taken by the reserved spot, so the nearest corner would leave it uncovered
        StackTileInfo at = StackTileUtils.findBestDropLocation(5, 5, 2, 2, tiles, h.floor, new HPoint(7, 5));
        HPoint p = at.getLocation();
        assertTrue(p.getX() <= 5 && p.getX() + 3 >= 7 && p.getY() <= 5 && p.getY() + 3 >= 7,
                "tile at " + p.getX() + "," + p.getY() + " must cover 5..6 x 5..6");
    }
}
