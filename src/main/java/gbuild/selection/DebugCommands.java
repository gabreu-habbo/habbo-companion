package gbuild.selection;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/** Test channel: lines written to a file next to the jar are run once, then the file is deleted. */
public final class DebugCommands {
    private DebugCommands() {}

    public static void watch(Path file, Consumer<String> run) {
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(300);
                    if (Files.exists(file)) {
                        String all = Files.readString(file, StandardCharsets.UTF_8);
                        Files.deleteIfExists(file);
                        for (String line : all.split("\\R")) if (!line.isBlank()) run.accept(line.trim());
                    }
                } catch (InterruptedException e) {
                    return;
                } catch (IOException | RuntimeException ignored) { }
            }
        }, "gbuild-debug-commands");
        t.setDaemon(true);
        t.start();
    }
}
