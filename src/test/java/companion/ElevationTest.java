package companion;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ElevationTest {

    @Test
    void theInstalledAppAsksForAdministratorOnce() {
        assertTrue(Elevation.shouldRelaunch("C:\\Apps\\Habbo Companion\\Habbo Companion.exe", List.of(), false));
        // already relaunched (the user said no, or it still cannot edit): open anyway, never loop
        assertFalse(Elevation.shouldRelaunch("C:\\Apps\\Habbo Companion\\Habbo Companion.exe", List.of("--elevated"), false));
    }

    @Test
    void noRelaunchWhenItCanAlreadyEditTheHostsFile() {
        assertFalse(Elevation.shouldRelaunch("C:\\Apps\\Habbo Companion\\Habbo Companion.exe", List.of(), true));
    }

    @Test
    void aPlainJavaRunIsLeftAlone() {
        // the development run starts java.exe with a classpath it could not repeat
        assertFalse(Elevation.shouldRelaunch("C:\\jre\\bin\\java.exe", List.of(), false));
        assertFalse(Elevation.shouldRelaunch("C:\\jre\\bin\\javaw.exe", List.of(), false));
        assertFalse(Elevation.shouldRelaunch(null, List.of(), false));
    }

    @Test
    void theRelaunchCommandQuotesThePath() {
        assertEquals("Start-Process -FilePath 'C:\\Ana''s\\Habbo Companion.exe' -ArgumentList '--elevated' -Verb RunAs",
                Elevation.startCommand("C:\\Ana's\\Habbo Companion.exe"));
    }
}
