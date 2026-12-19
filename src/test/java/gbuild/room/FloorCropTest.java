package gbuild.room;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FloorCropTest {

    static long t(int x, int y) { return FloorCrop.key(x, y); }

    @Test
    void squaresWithoutFurniGoAwayButTheDoorAndItsFrontStay() {
        String code = """
                0000
                0000
                0000""";
        // door at (0,1) facing east (2): (1,1) is in front of it; one furni at (3,2)
        FloorCrop.Result r = FloorCrop.crop(code, Set.of(t(3, 2)), 0, 1, 2);
        assertEquals("""
                xxxx
                00xx
                xxx0""", r.code());
        assertEquals(9, r.removed());
    }

    @Test
    void emptyEdgesOnTheRightAndBottomAreTrimmedNeverTheLeftOrTop() {
        String code = """
                00000
                00000
                00000
                00000""";
        FloorCrop.Result r = FloorCrop.crop(code, Set.of(t(1, 1)), 1, 2, 0);
        // door (1,2) facing north: (1,1) is its front, already kept
        assertEquals("xx\nx0\nx0", r.code());
    }

    @Test
    void heightsAndExistingHolesAreKept() {
        String code = """
                x12
                x3a""";
        FloorCrop.Result r = FloorCrop.crop(code, Set.of(t(1, 0), t(2, 1)), 1, 0, 4);
        assertEquals("""
                x1x
                x3a""", r.code());
        assertEquals(1, r.removed());
    }

    @Test
    void nothingToCutSaysSo() {
        FloorCrop.Result r = FloorCrop.crop("00\n00", Set.of(t(0, 0), t(1, 0), t(0, 1), t(1, 1)), 0, 0, 2);
        assertEquals(0, r.removed());
        assertEquals("00\n00", r.code());
    }
}
