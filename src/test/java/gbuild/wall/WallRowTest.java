package gbuild.wall;

import gbuild.room.WallLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WallRowTest {

    static WallRow.Item item(int id, String loc, int left, int right) {
        return new WallRow.Item(id, WallLocation.parse(loc), left, right);
    }

    @Test
    void firstStaysAndTheNextHangsRightAfterItOnTheRightWall() {
        Map<Integer, WallLocation> out = WallRow.line(List.of(
                item(1, ":w=5,2 l=0,-40 r", 0, 20),
                item(2, ":w=9,2 l=4,-60 r", 0, 20)), 2);
        assertEquals(":w=5,2 l=0,-40 r", out.get(1).format());
        // 22 px to the right of the first, following the wall down: half as much lower
        assertEquals(":w=5,2 l=22,-29 r", out.get(2).format());
    }

    @Test
    void crossingASquareMovesAlongTheLeftWall() {
        Map<Integer, WallLocation> out = WallRow.line(List.of(
                item(1, ":w=3,8 l=10,-50 l", 0, 38),
                item(2, ":w=3,2 l=0,-50 l", 0, 30)), 2);
        // 40 px to the right: one square up the left wall (y − 1) and 8 px; the wall rises, so 4 px higher
        assertEquals(":w=3,7 l=18,-54 l", out.get(2).format());
    }

    @Test
    void orderIsLeftToRightOnScreenAndPictureEdgesCount() {
        Map<Integer, WallLocation> out = WallRow.line(List.of(
                item(7, ":w=9,2 l=0,-40 r", -10, 10),
                item(3, ":w=4,2 l=0,-40 r", -5, 15)), 0);
        // item 3 is further left (x − y smaller): it stays; item 7's left edge (−10) touches 3's right edge (+15)
        assertEquals(":w=4,2 l=0,-40 r", out.get(3).format());
        assertEquals(":w=4,2 l=25,-28 r", out.get(7).format());
    }

    @Test
    void everyItemGoesOnTheWallOfTheFirst() {
        Map<Integer, WallLocation> out = WallRow.line(List.of(
                item(1, ":w=3,8 l=0,-50 l", 0, 10),
                item(2, ":w=9,1 l=0,-50 r", 0, 10)), 0);
        assertTrue(out.get(2).left());
    }

    @Test
    void oneOrNoneIsNothingToDo() {
        assertTrue(WallRow.line(List.of(), 2).isEmpty());
        assertEquals(1, WallRow.line(List.of(item(1, ":w=3,8 l=0,-50 l", 0, 10)), 2).size());
    }

    @Test
    void edgesComeFromTheWidestExtentOfThePicturesLayers() {
        // a window: frame from -2 to 36 px, glass layer inside it
        assertArrayEquals(new int[]{-2, 36}, WallRow.edges(List.of(new double[]{-2, 38}, new double[]{1.5, 30})));
        assertArrayEquals(new int[]{-3, 33}, WallRow.edges(List.of(new double[]{-2.5, 35.2})));
        assertNull(WallRow.edges(List.of()));
        assertNull(WallRow.edges(null));
    }

    @Test
    void wideWindowsDoNotOverlapWhenTheirRealWidthIsKnown() {
        // two 38 px windows on the right wall: the second starts 2 px after the first one ends
        Map<Integer, WallLocation> out = WallRow.line(List.of(item(1, ":w=3,1 l=0,40 r", -2, 36),
                item(2, ":w=3,1 l=10,45 r", -2, 36)), 2);
        assertEquals(WallRow.screenX(out.get(1)) + 36 + 2 + 2, WallRow.screenX(out.get(2)));
    }
}
