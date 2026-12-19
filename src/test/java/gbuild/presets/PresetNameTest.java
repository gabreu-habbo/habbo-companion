package gbuild.presets;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PresetNameTest {

    @Test
    void namesLikeGPresets() {
        assertEquals(PresetsController.NO_NAME, PresetsController.nameProblem("  "));
        assertEquals(PresetsController.BAD_NAME, PresetsController.nameProblem("sala/1"));
        assertNull(PresetsController.nameProblem("Sala 1 - wired"));
    }
}
