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
}
