package gbuild.copy;

import extension.tools.RoomFixture;
import gearth.extensions.parsers.HFloorItem;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class StackTilePickTest {

    static final HFloorItem TILE = RoomFixture.item(50, 1, 3, 3, 0, 0), OTHER = RoomFixture.item(60, 1, 8, 8, 0, 0);

    @Test
    void theGhostsTileFromTheEngineWhenItKnowsIt() {
        assertSame(TILE, GBuildPresetHost.pickStackTile(50, Map.of(50, TILE)::get, id -> Optional.empty(), () -> OTHER));
    }

    @Test
    void theGhostsTileFromGBuildWhenTheEngineMissedIt() {
        // the engine's room data did not have the tile the player already had in the room
        assertSame(TILE, GBuildPresetHost.pickStackTile(50, id -> null, id -> id == 50 ? Optional.of(TILE) : Optional.empty(),
                () -> null));
    }

    @Test
    void anyTileTheEngineSeesWhenTheGhostHasNone() {
        assertSame(OTHER, GBuildPresetHost.pickStackTile(-1, id -> null, id -> Optional.empty(), () -> OTHER));
        assertNull(GBuildPresetHost.pickStackTile(-1, id -> null, id -> Optional.empty(), () -> null));
    }
}
