package companion.ui;

import companion.engine.Engine;
import gbuild.ui.Motion;
import javafx.application.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GateTest {

    @BeforeAll
    static void fx() {
        try { Platform.startup(() -> { }); } catch (IllegalStateException alreadyRunning) { }
    }

    @AfterEach
    void back() { Motion.setOn(true); }

    @Test
    void eachConnectionStageLightsItsStep() {
        Gate g = new Gate(null);
        g.status(Engine.Status.STARTING);
        assertEquals(0, g.step());
        g.status(Engine.Status.WAITING);
        assertEquals(1, g.step(), "ready: now the game has to open");
        g.status(Engine.Status.JOINING);
        assertEquals(2, g.step(), "the game opened: now the login");
        g.status(Engine.Status.CONNECTED);
        assertEquals(2, g.step(), "connected, but it only leaves when the player is in the hotel");
        assertTrue(g.isVisible());
    }

    @Test
    void noPermissionIsShownAsAnErrorOnTheFirstStep() {
        Gate g = new Gate(null);
        g.status(Engine.Status.NO_PERMISSION);
        assertEquals(0, g.step());
        assertTrue(g.failed());
        g.status(Engine.Status.WAITING);
        assertFalse(g.failed(), "a later stage clears the error");
    }

    @Test
    void itLeavesOnlyWhenThePlayerIsInTheHotel() {
        Motion.setOn(false);
        Gate g = new Gate(null);
        g.status(Engine.Status.CONNECTED);
        boolean[] after = {false};
        g.welcome("Jogador", () -> after[0] = true);
        assertFalse(g.isVisible());
        assertTrue(after[0], "the app comes in after the gate");
        g.welcome("Jogador", () -> fail("no second entrance while the app is shown"));
    }

    @Test
    void aLostConnectionBringsItBackWaitingForTheGame() {
        Motion.setOn(false);
        Gate g = new Gate(null);
        g.welcome("Jogador", () -> { });
        g.lost();
        assertTrue(g.isVisible());
        assertEquals(1, g.step());
    }

    @Test
    void theStoppedStatusChangesNothing() {
        Gate g = new Gate(null);
        g.status(Engine.Status.JOINING);
        g.status(Engine.Status.STOPPED);
        assertEquals(2, g.step());
    }
}
