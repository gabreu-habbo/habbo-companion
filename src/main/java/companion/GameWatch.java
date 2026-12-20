package companion;

import java.util.function.BooleanSupplier;

/**
 * Decides when the game is closed for good, so the app closes with it. A dropped connection is not enough: the
 * game drops and remakes it while logging in. The app closes once the game client (Habbo.exe) it saw is gone.
 */
final class GameWatch {

    private boolean connected, seen;

    synchronized void connected(boolean clientRunning) {
        connected = true;
        seen |= clientRunning;
    }

    synchronized void ended() { connected = false; }

    /** Reads the process list only while the game is away and was seen before. */
    synchronized boolean shouldClose(BooleanSupplier clientRunning) {
        if (connected || !seen) return false;
        return !clientRunning.getAsBoolean();
    }

    static boolean isGameClient(String command) {
        if (command == null) return false;
        String name = command.substring(Math.max(command.lastIndexOf('\\'), command.lastIndexOf('/')) + 1);
        return name.equalsIgnoreCase("Habbo.exe");
    }

    static boolean clientRunning() {
        return ProcessHandle.allProcesses().anyMatch(p -> isGameClient(p.info().command().orElse(null)));
    }
}
