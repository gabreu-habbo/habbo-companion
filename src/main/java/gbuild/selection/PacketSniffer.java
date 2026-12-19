package gbuild.selection;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalTime;
import java.util.HexFormat;
import java.util.Set;

/**
 * Study aid: while on, writes the packets the game exchanges to a log file (read only, never blocks or changes them).
 * Skips the noisy ones (pings, avatar status) so wired/catalog/placement packets stand out.
 */
public class PacketSniffer {

    private static final Set<Integer> NOISY_IN = Set.of(1640, 3529, 2552, 3311, 2933, 2121, 3027);  // ping, avatar updates
    private final Path file;
    private volatile boolean on;

    public PacketSniffer(Path file) { this.file = file; }

    public void setOn(boolean on) { this.on = on; }
    public boolean isOn() { return on; }

    public void record(boolean toServer, int header, byte[] bytes) {
        if (!on || (!toServer && NOISY_IN.contains(header))) return;
        // big packets (room lists, furni lists) only get their size: enough to see they went through
        String body = bytes.length > 20000 ? "[" + bytes.length + " bytes]" : HexFormat.of().formatHex(bytes);
        String line = LocalTime.now() + (toServer ? " OUT " : " IN  ") + header + " " + body + "\n";
        try {
            Files.writeString(file, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) { }
    }
}
