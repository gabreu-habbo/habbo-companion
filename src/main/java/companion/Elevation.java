package companion;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;

/**
 * The engine edits the hosts file (as G-Earth does), which needs administrator rights. The installed app asks for
 * them itself: opened without them, it starts itself again through Windows' "run as administrator" prompt, once.
 */
final class Elevation {

    static final String FLAG = "--elevated";
    private static final Path HOSTS = Path.of(System.getenv().getOrDefault("SystemRoot", "C:\\Windows"),
            "System32", "drivers", "etc", "hosts");

    private Elevation() { }

    /** True: start again as administrator and close this one. */
    static boolean shouldRelaunch(String command, List<String> args, boolean canEditHosts) {
        if (canEditHosts || args.contains(FLAG) || command == null) return false;
        String exe = Path.of(command).getFileName().toString().toLowerCase(Locale.ROOT);
        return exe.endsWith(".exe") && !exe.equals("java.exe") && !exe.equals("javaw.exe");
    }

    static String startCommand(String exe) {
        return "Start-Process -FilePath '" + exe.replace("'", "''") + "' -ArgumentList '" + FLAG + "' -Verb RunAs";
    }

    static boolean canEditHosts() {
        try (FileChannel ignored = FileChannel.open(HOSTS, StandardOpenOption.WRITE)) {
            return true;                    // opened for writing, nothing written
        } catch (IOException | SecurityException e) {
            return false;
        }
    }

    /** On Windows, when needed: asks for administrator and returns true when the new copy started (close this one). */
    static boolean relaunchIfNeeded(String[] args) {
        if (!System.getProperty("os.name", "").startsWith("Windows")) return false;
        String command = ProcessHandle.current().info().command().orElse(null);
        if (!shouldRelaunch(command, List.of(args), canEditHosts())) return false;
        try {
            Process p = new ProcessBuilder("powershell", "-NoProfile", "-WindowStyle", "Hidden", "-Command", startCommand(command))
                    .redirectErrorStream(true).start();
            p.getInputStream().readAllBytes();
            return p.waitFor() == 0;         // non-zero: the user said no; open here, the app explains what is missing
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
