package gbuild.move;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DirectionTest {

    @Test
    void tileAxesAreTheDiagonalArrows() {
        assertEquals(1, Direction.DOWN_RIGHT.dx);  assertEquals(0, Direction.DOWN_RIGHT.dy);
        assertEquals(-1, Direction.UP_LEFT.dx);    assertEquals(0, Direction.UP_LEFT.dy);
        assertEquals(0, Direction.DOWN_LEFT.dx);   assertEquals(1, Direction.DOWN_LEFT.dy);
        assertEquals(0, Direction.UP_RIGHT.dx);    assertEquals(-1, Direction.UP_RIGHT.dy);
    }

    @Test
    void straightScreenArrowsMoveOnBothAxes() {
        assertEquals(1, Direction.RIGHT.dx); assertEquals(-1, Direction.RIGHT.dy);
        assertEquals(-1, Direction.LEFT.dx);  assertEquals(1, Direction.LEFT.dy);
        assertEquals(1, Direction.DOWN.dx);   assertEquals(1, Direction.DOWN.dy);
        assertEquals(-1, Direction.UP.dx);    assertEquals(-1, Direction.UP.dy);
    }

    @Test
    void gridPlacesEveryArrowAroundTheCenter() {
        Set<String> cells = new HashSet<>();
        for (Direction d : Direction.values()) {
            assertFalse(d.row == 1 && d.col == 1, "center is the step button");
            assertTrue(cells.add(d.row + "," + d.col), "one arrow per cell");
        }
        assertEquals(0, Direction.UP_LEFT.row);   assertEquals(0, Direction.UP_LEFT.col);
        assertEquals(2, Direction.DOWN_RIGHT.row); assertEquals(2, Direction.DOWN_RIGHT.col);
    }

    @Test
    void numpadKeysFollowTheGrid() {
        assertEquals(Direction.UP_LEFT, Direction.fromNumpad(7));
        assertEquals(Direction.UP, Direction.fromNumpad(8));
        assertEquals(Direction.DOWN_RIGHT, Direction.fromNumpad(3));
        assertNull(Direction.fromNumpad(5));
    }

    @Test
    void stepCyclesOneThreeNine() {
        assertEquals(3, Direction.nextStep(1));
        assertEquals(9, Direction.nextStep(3));
        assertEquals(1, Direction.nextStep(9));
    }
}
