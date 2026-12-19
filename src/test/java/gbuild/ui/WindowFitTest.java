package gbuild.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WindowFitTest {

    /** A 1366x768 laptop at 125%: 1093x614 usable, taskbar below. */
    private static final WindowFit.Box LAPTOP = new WindowFit.Box(0, 0, 1093, 574);

    @Test
    void aWindowThatFitsStaysAsItIs() {
        WindowFit.Box w = new WindowFit.Box(100, 50, 420, 500);
        assertEquals(w, WindowFit.fit(w, LAPTOP));
    }

    @Test
    void aWindowTallerThanTheScreenIsCutToItAndTheContentScrolls() {
        WindowFit.Box f = WindowFit.fit(new WindowFit.Box(100, 50, 420, 900), LAPTOP);
        assertEquals(574 - 2 * WindowFit.MARGIN, f.h());
        assertEquals(WindowFit.MARGIN, f.y(), "moved up so the bottom is on the screen");
        assertEquals(100, f.x());
    }

    @Test
    void aWindowHangingOffTheBottomOrRightIsPulledBackIn() {
        WindowFit.Box f = WindowFit.fit(new WindowFit.Box(900, 300, 420, 500), LAPTOP);
        assertEquals(1093 - WindowFit.MARGIN - 420, f.x());
        assertEquals(574 - WindowFit.MARGIN - 500, f.y());
        assertEquals(420, f.w());
        assertEquals(500, f.h());
    }

    @Test
    void aSecondScreenOnTheLeftKeepsItsOwnCoordinates() {
        WindowFit.Box left = new WindowFit.Box(-1920, 0, 1920, 1040);
        WindowFit.Box w = new WindowFit.Box(-500, 100, 420, 700);
        assertEquals(w, WindowFit.fit(w, left));
        assertEquals(-1920 + WindowFit.MARGIN, WindowFit.fit(new WindowFit.Box(-2000, 100, 420, 700), left).x());
    }
}
