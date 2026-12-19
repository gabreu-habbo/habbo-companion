package gbuild.room;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WallLocationTest {

    @Test
    void parseStepFormatRoundTrip() {
        WallLocation loc = WallLocation.parse(":w=3,10 l=12,40 r");
        assertEquals(new WallLocation(3, 10, 12, 40, false), loc);
        assertEquals(":w=3,10 l=13,38 r", loc.step(0, 0, 1, -2).format());
    }

    @Test
    void leftSideKeepsL() {
        assertEquals(":w=0,5 l=-4,7 l", WallLocation.parse(":w=0,5 l=-4,7 l").format());
    }

    @Test
    void stepMovesTile() {
        assertEquals(":w=4,9 l=12,40 r", WallLocation.parse(":w=3,10 l=12,40 r").step(1, -1, 0, 0).format());
    }

    @Test
    void invalidTextGivesNull() {
        assertNull(WallLocation.tryParse("abc"));
    }
}
