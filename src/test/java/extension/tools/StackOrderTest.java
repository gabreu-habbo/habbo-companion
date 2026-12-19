package extension.tools;

import extension.tools.presetconfig.furni.PresetFurni;
import gearth.extensions.parsers.HPoint;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StackOrderTest {

    static PresetFurni f(int id, String cls, int x, int y, double z) {
        return new PresetFurni(id, cls, new HPoint(x, y, z), 0, null);
    }

    static List<Integer> ids(List<PresetFurni> l) { return l.stream().map(PresetFurni::getFurniId).toList(); }

    @Test
    void oneWholeStackIsBuiltBeforeTheNext() {
        List<PresetFurni> in = List.of(
                f(1, "wf_act_a", 0, 0, 0.0), f(2, "wf_act_b", 1, 0, 0.0),
                f(3, "wf_act_c", 0, 0, 1.0), f(4, "chair", 1, 0, 1.0), f(5, "wf_cnd_d", 0, 0, 0.5));
        assertEquals(List.of(1, 5, 3, 2, 4), ids(GPresetImporter.stackByStack(in)));
    }

    @Test
    void triggersGoLastInTheirOwnStack() {
        List<PresetFurni> in = List.of(
                f(1, "wf_trg_walks", 0, 0, 0.0), f(2, "wf_act_move", 0, 0, 0.5),
                f(3, "wf_trg_says", 2, 0, 0.0), f(4, "wf_act_show", 2, 0, 0.5));
        assertEquals(List.of(2, 1, 4, 3), ids(GPresetImporter.stackByStack(in)));
    }
}
