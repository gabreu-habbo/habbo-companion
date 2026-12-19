package gbuild.character;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LookBookTest {

    static final String FIG = "hr-115-42.hd-195-19.ch-3030-82.lg-275-1408";

    @TempDir Path dir;

    @Test
    void savedLooksAreThereNextTime() {
        LookBook a = new LookBook(dir.resolve("looks.json"));
        a.save("Festa", "M", FIG);
        LookBook b = new LookBook(dir.resolve("looks.json"));
        assertEquals(List.of(new Look("Festa", "M", FIG)), b.all());
    }

    @Test
    void sameNameReplacesTheOldLook() {
        LookBook a = new LookBook(dir.resolve("looks.json"));
        a.save("Festa", "M", FIG);
        a.save("festa", "F", "hr-1-1");
        assertEquals(List.of(new Look("festa", "F", "hr-1-1")), a.all());
    }

    @Test
    void aLookWithoutNameGetsOne() {
        LookBook a = new LookBook(dir.resolve("looks.json"));
        assertEquals("Look 1", a.save("  ", "M", FIG).name());
        assertEquals("Look 2", a.save("", "M", "hr-1-1").name());
    }

    @Test
    void removedLooksStayRemoved() {
        LookBook a = new LookBook(dir.resolve("looks.json"));
        a.save("A", "M", FIG);
        a.save("B", "F", FIG);
        a.remove("A");
        assertEquals(List.of("B"), new LookBook(dir.resolve("looks.json")).all().stream().map(Look::name).toList());
    }

    @Test
    void onlyRealFiguresAreKept() {
        assertTrue(Look.validFigure(FIG));
        assertFalse(Look.validFigure(""));
        assertFalse(Look.validFigure("hr-1-1<script>"));
        assertThrows(IllegalArgumentException.class, () -> new LookBook(dir.resolve("x.json")).save("x", "M", "não é look"));
    }

    @Test
    void aBrokenFileStartsEmptyInsteadOfCrashing() throws Exception {
        java.nio.file.Files.writeString(dir.resolve("looks.json"), "{quebrado");
        assertTrue(new LookBook(dir.resolve("looks.json")).all().isEmpty());
    }
}
