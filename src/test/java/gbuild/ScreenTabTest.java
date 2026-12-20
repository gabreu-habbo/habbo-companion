package gbuild;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScreenTabTest {

    @Test
    void copiarLivesInsideTheMoverTab() {
        assertEquals(GBuild.Screen.MOVER, GBuild.Screen.COPIAR.tab());
        assertEquals(GBuild.Screen.MOVER, GBuild.Screen.MOVER.tab());
    }

    @Test
    void everyOtherScreenIsItsOwnTab() {
        for (GBuild.Screen s : GBuild.Screen.values())
            if (s != GBuild.Screen.COPIAR) assertEquals(s, s.tab(), s.name());
    }
}
