package extension.tools;

import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.wired.PresetWireds;
import gearth.extensions.parsers.HPoint;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class PresetOriginTest {

    static PresetConfig empty() {
        return new PresetConfig(new ArrayList<>(), new PresetWireds(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new HashMap<>()),
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    }

    @Test
    void originSurvivesJson() {
        PresetConfig c = empty();
        c.setOrigin(new HPoint(7, 3));
        PresetConfig back = new PresetConfig(c.toJsonObject());
        assertEquals(7, back.getOrigin().getX());
        assertEquals(3, back.getOrigin().getY());
    }

    @Test
    void oldFileHasNoOrigin() {
        assertNull(new PresetConfig(empty().toJsonObject()).getOrigin());
    }

    @Test
    void floorPlanSurvivesJsonAndIsOptional() {
        PresetConfig c = empty();
        assertNull(new PresetConfig(c.toJsonObject()).getFloorPlan());
        c.setFloorPlan("xx00\n0000");
        assertEquals("xx00\n0000", new PresetConfig(c.toJsonObject()).getFloorPlan());
    }
}
