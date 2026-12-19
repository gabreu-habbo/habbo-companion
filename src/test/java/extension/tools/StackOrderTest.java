package extension.tools;

import extension.tools.presetconfig.furni.PresetFurni;
import gearth.extensions.parsers.HPoint;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The order G-Presets moves furni into place: the preset's own order, every trigger after everything else. */
class StackOrderTest {

    static PresetFurni f(int id, String cls, int x, int y, double z) {
        return new PresetFurni(id, cls, new HPoint(x, y, z), 0, null);
    }

    static List<Integer> ids(List<PresetFurni> l) { return l.stream().map(PresetFurni::getFurniId).toList(); }

    @Test
    void everyEffectAndWiredGoesBeforeAnyTrigger() {
        List<PresetFurni> in = List.of(
                f(1, "wf_trg_walks", 0, 0, 0.0), f(2, "wf_act_move", 0, 0, 0.5),
                f(3, "wf_trg_says", 2, 0, 0.0), f(4, "wf_act_show", 2, 0, 0.5), f(5, "wf_cnd_x", 2, 0, 1.0));
        assertEquals(List.of(2, 4, 5, 1, 3), ids(GPresetImporter.gPresetsOrder(in)));
    }

    @Test
    void otherwiseThePresetsOwnOrderIsKept() {
        List<PresetFurni> in = List.of(
                f(1, "chair", 3, 0, 1.0), f(2, "wf_act_a", 0, 0, 0.0), f(3, "wf_slc_b", 1, 0, 0.0));
        assertEquals(List.of(1, 2, 3), ids(GPresetImporter.gPresetsOrder(in)));
    }

    @Test
    void theMoveOrderAlsoLeavesTriggersForLast() {
        List<PresetFurni> in = List.of(
                f(1, "wf_trg_walks", 0, 0, 0.0), f(2, "wf_act_move", 0, 0, 0.5),
                f(3, "wf_trg_says", 2, 0, 0.0), f(4, "wf_act_show", 2, 0, 0.5));
        assertEquals(List.of(2, 4, 1, 3), ids(GPresetImporter.moveOrder(in, p -> new int[]{1, 1}, new int[]{1, 1})));
    }
}
