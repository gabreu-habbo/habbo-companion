package gbuild.presets;

import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.furni.PresetFurni;
import extension.tools.presetconfig.wired.PresetWireds;
import gearth.extensions.parsers.HPoint;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PresetIsoTest {

    static PresetConfig cfg(PresetFurni... f) {
        List<PresetFurni> furni = new ArrayList<>(List.of(f));
        furni.forEach(x -> x.setFurniName(x.getClassName()));
        return new PresetConfig(furni, new PresetWireds(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new HashMap<>()),
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    }

    @Test
    void drawOrderIsBackToFront() {
        PresetConfig c = cfg(new PresetFurni(1, "a", new HPoint(2, 2, 0.0), 0, null),
                new PresetFurni(2, "b", new HPoint(0, 0, 0.0), 0, null),
                new PresetFurni(3, "wf_trg_state_changed", new HPoint(0, 0, 1.0), 0, null));
        List<PresetIso.Box> boxes = PresetIso.boxes(c, cls -> new int[]{1, 1});
        assertEquals(List.of("b", "wf_trg_state_changed", "a"), boxes.stream().map(PresetIso.Box::cls).toList());
        assertEquals(PresetIso.Kind.TRIGGER, boxes.get(1).kind());
        assertEquals(PresetIso.Kind.FURNI, boxes.get(0).kind());
    }

    @Test
    void boxUsesTheTurnedFurniSize() {
        PresetIso.Box b = PresetIso.boxes(cfg(new PresetFurni(1, "sofa", new HPoint(1, 1, 0.0), 2, null)),
                cls -> new int[]{2, 1}).get(0);
        assertEquals(1, b.w());
        assertEquals(2, b.h());
    }

    @Test
    void boxKeepsTheFurniDirection() {
        PresetIso.Box b = PresetIso.boxes(cfg(new PresetFurni(1, "sofa", new HPoint(1, 1, 0.0), 6, null)),
                cls -> new int[]{2, 1}).get(0);
        assertEquals(6, b.dir());
    }

    @Test
    void furniPicturesHangFromTheCenterOfTheirFirstSquare() {
        assertArrayEquals(new double[]{-32, 64}, PresetIso.anchor(2, 3, 1.0), 1e-9);
    }

    @Test
    void screenIsHabboIsometric() {
        assertArrayEquals(new double[]{32, 16 - 32}, PresetIso.screen(1, 0, 1), 1e-9);
    }

    @Test
    void heightComesFromWhatIsStackedOnTop() {
        PresetConfig c = cfg(new PresetFurni(1, "table", new HPoint(0, 0, 0.0), 0, null),
                new PresetFurni(2, "lamp", new HPoint(0, 0, 1.2), 0, null),
                new PresetFurni(3, "wf_act_toggle_state", new HPoint(3, 3, 0.0), 0, null));
        List<PresetIso.Box> boxes = PresetIso.boxes(c, cls -> new int[]{1, 1});
        assertEquals(1.2, boxes.stream().filter(b -> b.cls().equals("table")).findFirst().orElseThrow().height(), 1e-9);
        assertEquals(PresetIso.FURNI_HEIGHT, boxes.stream().filter(b -> b.cls().equals("lamp")).findFirst().orElseThrow().height(), 1e-9);
        assertEquals(PresetIso.WIRED_HEIGHT, boxes.stream().filter(b -> b.cls().startsWith("wf_")).findFirst().orElseThrow().height(), 1e-9);
    }

    @Test
    void furniTheGameDoesNotKnowAreLeftOutLikeInTheGhost() {
        PresetConfig c = cfg(new PresetFurni(1, "chair", new HPoint(0, 0, 0.0), 0, null),
                new PresetFurni(2, "gone_furni", new HPoint(1, 0, 0.0), 0, null));
        assertEquals(List.of("chair"), PresetIso.boxes(c, cls -> new int[]{1, 1}, cls -> !cls.equals("gone_furni"))
                .stream().map(PresetIso.Box::cls).toList());
    }
}
