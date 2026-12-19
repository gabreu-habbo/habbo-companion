package gbuild.character;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AntiAfkTest {

    static final long MIN = 60_000;

    @Test
    void offSendsNothing() {
        AntiAfk a = new AntiAfk();
        assertFalse(a.due(100 * MIN));
    }

    @Test
    void sendsOncePerIntervalWithoutActivity() {
        AntiAfk a = new AntiAfk();
        a.setOn(true, 0);
        assertFalse(a.due(3 * MIN));
        assertTrue(a.due(4 * MIN));
        assertFalse(a.due(4 * MIN + 1000));
        assertTrue(a.due(8 * MIN));
    }

    @Test
    void anythingThePlayerDoesPushesItBack() {
        AntiAfk a = new AntiAfk();
        a.setOn(true, 0);
        a.activity(3 * MIN);
        assertFalse(a.due(5 * MIN));
        assertTrue(a.due(7 * MIN));
    }

    @Test
    void leavingTheRoomTurnsItOff() {
        AntiAfk a = new AntiAfk();
        a.setOn(true, 0);
        assertTrue(a.roomLeft());
        assertFalse(a.isOn());
        assertFalse(a.roomLeft());
        assertFalse(a.due(60 * MIN));
    }

    @Test
    void intervalChoices() {
        AntiAfk a = new AntiAfk();
        assertEquals(4, a.minutes());
        a.nextInterval();
        assertEquals(8, a.minutes());
        a.nextInterval();
        assertEquals(2, a.minutes());
        a.setMinutes(99);
        assertEquals(4, a.minutes());
    }
}
