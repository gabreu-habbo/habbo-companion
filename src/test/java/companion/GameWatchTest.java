package companion;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GameWatchTest {

    @Test
    void onlyTheGameClientCounts() {
        assertTrue(GameWatch.isGameClient("C:\\Users\\x\\AppData\\Roaming\\Habbo Launcher\\downloads\\air\\47\\Habbo.exe"));
        assertTrue(GameWatch.isGameClient("C:\\Games\\HABBO.EXE"));
        assertFalse(GameWatch.isGameClient("C:\\Program Files\\Habbo Companion\\Habbo Companion.exe"));
        assertFalse(GameWatch.isGameClient("C:\\Program Files\\Habbo Launcher\\Habbo Launcher.exe"));
        assertFalse(GameWatch.isGameClient(null));
    }

    @Test
    void closesWhenTheGameIsGoneAfterItWasSeen() {
        GameWatch w = new GameWatch();
        w.connected(true);
        w.ended();
        assertTrue(w.shouldClose(() -> false));
    }

    @Test
    void aShortDropWhileTheGameIsStillOpenKeepsTheAppOpen() {
        GameWatch w = new GameWatch();
        w.connected(true);
        w.ended();
        assertFalse(w.shouldClose(() -> true));
        w.connected(true);
        assertFalse(w.shouldClose(() -> false), "connected again: nothing to close");
    }

    @Test
    void neverClosesIfTheGameWasNeverSeen() {
        GameWatch w = new GameWatch();
        assertFalse(w.shouldClose(() -> false), "app opened before the game");
        w.connected(false);
        w.ended();
        assertFalse(w.shouldClose(() -> false), "a client the app does not know (not Habbo.exe)");
    }

    @Test
    void whileConnectedTheProcessListIsNotRead() {
        GameWatch w = new GameWatch();
        w.connected(true);
        assertFalse(w.shouldClose(() -> { throw new AssertionError("read the process list"); }));
    }
}
