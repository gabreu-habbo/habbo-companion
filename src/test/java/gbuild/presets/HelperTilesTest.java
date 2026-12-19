package gbuild.presets;

import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.binding.PresetWiredFurniBinding;
import extension.tools.presetconfig.furni.PresetFurni;
import extension.tools.presetconfig.wired.PresetWireds;
import gearth.extensions.parsers.HPoint;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HelperTilesTest {

    static PresetFurni f(int id, String cls) { return new PresetFurni(id, cls, new HPoint(id, 0, 0), 0, null); }

    static PresetConfig cfg(List<PresetFurni> furni, List<PresetWiredFurniBinding> bindings) {
        PresetWireds none = new PresetWireds(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                new ArrayList<>(), new ArrayList<>(), new HashMap<>());
        return new PresetConfig(new ArrayList<>(furni), none, new ArrayList<>(bindings), new ArrayList<>(), new ArrayList<>());
    }

    @Test
    void aStackTileLeftInThePresetIsTakenOut() {
        PresetConfig c = cfg(List.of(f(1, "chair"), f(2, "tile_stackmagic6x6"), f(3, "tile_stackmagic2*4")), List.of());
        assertEquals(2, HelperTiles.strip(c));
        assertEquals(List.of(1), c.getFurniture().stream().map(PresetFurni::getFurniId).toList());
    }

    @Test
    void aStackTileAWiredMovesStays() {
        PresetWiredFurniBinding b = new PresetWiredFurniBinding(2, 9, new HPoint(0, 0), null, null, null);
        PresetConfig c = cfg(List.of(f(1, "chair"), f(2, "tile_stackmagic")), List.of(b));
        assertEquals(0, HelperTiles.strip(c));
        assertEquals(2, c.getFurniture().size());
    }

    @Test
    void aPresetWithoutTilesIsUntouched() {
        PresetConfig c = cfg(List.of(f(1, "chair")), List.of());
        assertEquals(0, HelperTiles.strip(c));
        assertEquals(0, HelperTiles.strip(null));
    }
}
