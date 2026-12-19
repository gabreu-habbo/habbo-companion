package companion.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WindowChromeTest {

    @Test
    void windowsWantsColorsAsBlueGreenRed() {
        assertEquals(0x001b1716, WindowChrome.colorRef("#16171b"));   // the app's ground
        assertEquals(0x00f2eeec, WindowChrome.colorRef("#eceef2"));   // its text
    }
}
