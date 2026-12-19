package gbuild.selection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PacketSnifferTest {

    @Test
    void bigPacketsAreNotedWithTheirSizeOnly(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("sniff.log");
        PacketSniffer s = new PacketSniffer(f);
        s.setOn(true);
        s.record(false, 3447, new byte[25000]);
        String log = Files.readString(f);
        assertTrue(log.contains(" IN  3447 [25000 bytes]"), log);
        assertFalse(log.contains("0000000000"), "the content of a big packet is left out");
    }
}
