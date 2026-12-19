package companion;

import java.nio.file.Path;
import java.util.Locale;

/**
 * Where the installed app keeps what the user makes (presets, looks, log, cache): %APPDATA%\Habbo Companion.
 * The program folder (Program Files) stays read-only, so nothing in it can be swapped by an unprivileged program.
 */
final class DataDir {

    static final String HOME = "gbuild.home";

    private DataDir() { }

    /** The data folder for the installed exe, or null for the development run (java.exe) or no %APPDATA%. */
    static String forInstalled(String command, String appData) {
        if (command == null || appData == null || appData.isBlank()) return null;
        String exe = Path.of(command).getFileName().toString().toLowerCase(Locale.ROOT);
        if (!exe.endsWith(".exe") || exe.equals("java.exe") || exe.equals("javaw.exe")) return null;
        return Path.of(appData, HabboCompanion.NAME).toString();
    }

    /** Points presets, the log and the cache at the data folder when running installed. */
    static void apply() {
        String dir = forInstalled(ProcessHandle.current().info().command().orElse(null), System.getenv("APPDATA"));
        if (dir == null) return;
        System.setProperty(HOME, dir);
        System.setProperty("gbuild.presets", Path.of(dir, "presets").toString());
        System.setProperty("gearth.cache.dir", Path.of(dir, "Cache").toString());
        Path.of(dir).toFile().mkdirs();
    }
}
