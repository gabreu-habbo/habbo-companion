package gbuild.presets;

import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.furni.PresetFurni;
import extension.tools.presetconfig.wired.PresetWireds;
import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;
import gearth.extensions.parsers.HPoint;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PresetGhostTest {

    static PresetConfig cfg() {
        List<PresetFurni> furni = new ArrayList<>(List.of(
                new PresetFurni(1, "chair", new HPoint(0, 0, 0.0), 0, "1"),
                new PresetFurni(2, "table", new HPoint(1, 2, 1.5), 2, null),
                new PresetFurni(3, "mystery", new HPoint(0, 1, 0.0), 0, null)));
        furni.forEach(f -> f.setFurniName(f.getClassName()));
        return new PresetConfig(furni, new PresetWireds(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new HashMap<>()),
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    }

    static final Map<String, Integer> TYPES = Map.of("chair", 5, "table", 6);

    final RoomModel room = new RoomModel();

    PresetGhostTest() { room.setFloorPlan("x111\r1111\r1111\r1111\r"); }

    @Test
    void piecesSitAtRootPlusLocationOnTheFloor() {
        PresetGhost g = PresetGhost.of(cfg(), new HPoint(1, 1), room, TYPES::get);
        assertEquals(List.of(new FloorFurni(-1, 5, 1, 1, 1.0, 0), new FloorFurni(-2, 6, 2, 3, 2.5, 2)), g.pieces());
        assertEquals(Map.of(1, -1, 2, -2), g.cfg().getSourceIds());
        assertEquals(-2, g.sources().get(-2).getId());
        assertEquals(6, g.sources().get(-2).getTypeId());
    }

    @Test
    void unknownClassIsSkipped() {
        PresetGhost g = PresetGhost.of(cfg(), new HPoint(1, 1), room, TYPES::get);
        assertEquals(List.of("mystery"), g.skipped());
        assertEquals(2, g.pieces().size());
    }

    @Test
    void noFloorUnderTheRootCountsAsLevelZero() {
        RoomModel holes = new RoomModel();
        holes.setFloorPlan("xxxx\rxxxx\r");
        assertEquals(0.0, PresetGhost.of(cfg(), new HPoint(0, 0), holes, TYPES::get).pieces().get(0).z());
    }
}
