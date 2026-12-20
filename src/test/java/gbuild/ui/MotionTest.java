package gbuild.ui;

import javafx.scene.layout.Region;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MotionTest {

    @AfterEach
    void back() { Motion.setOn(true); }

    @Test
    void theSpringOvershootsAndSettles() {
        assertEquals(0, Motion.SPRING.interpolate(0.0, 1.0, 0.0), 1e-9);
        assertEquals(1, Motion.SPRING.interpolate(0.0, 1.0, 1.0), 1e-9);
        assertTrue(Motion.SPRING.interpolate(0.0, 1.0, 0.7) > 1.0, "passes the target a little before settling");
    }

    @Test
    void switchedOffEveryNodeLandsAtOnceInItsFinalState() {
        Motion.setOn(false);
        Region n = new Region();
        n.setOpacity(0.2);
        n.setTranslateX(30);
        Motion.enter(n, 22, 0);
        assertEquals(1, n.getOpacity(), 1e-9);
        assertEquals(0, n.getTranslateX(), 1e-9);

        Region badge = new Region();
        badge.setScaleX(0);
        Motion.popIn(badge);
        assertEquals(1, badge.getScaleX(), 1e-9);

        boolean[] done = {false};
        Motion.popOut(badge, () -> done[0] = true);
        assertTrue(done[0], "what comes after the animation still runs");

        Region pin = new Region();
        Motion.tilt(pin, 35);
        assertEquals(35, pin.getRotate(), 1e-9);
    }

    @Test
    void theSlidingMarkJumpsWhenOffAndRemembersWhereItIs() {
        Motion.setOn(false);
        Slide s = new Slide("gb-main-pill", false);
        assertTrue(s.place("main", 0, 4, 100, 4, 32));
        assertEquals(4, s.x(), 1e-9);
        assertFalse(s.place("main", 0, 4, 100, 4, 32), "same spot: nothing to do");
        assertTrue(s.place("main", 1, 110, 90, 4, 32));
        assertEquals(110, s.x(), 1e-9);
        assertEquals(90, s.width(), 1e-9);
    }

    @Test
    void theMarkOnlySlidesBetweenTabsOfTheSameRow() {
        Slide s = new Slide("gb-sub-line", true);
        s.place("build", 0, 0, 80, 38, 2);
        assertTrue(s.slides("build", 2), "another tab in the same row");
        assertFalse(s.slides("build", 0), "same tab");
        assertFalse(s.slides("presets", 1), "a new row of tabs appears in place");
    }
}
