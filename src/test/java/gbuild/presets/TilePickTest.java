package gbuild.presets;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TilePickTest {

    final TilePick pick = new TilePick();
    final List<String> got = new ArrayList<>();

    @Test
    void aWalkAfterAFurniClickWinsTheFloorSquare() {
        pick.await((x, y) -> got.add(x + "," + y));
        long g = pick.hint(4, 4);              // clicked a rug at its corner (4,4)...
        assertTrue(pick.offer(5, 6));          // ...the walk says the square was (5,6)
        assertFalse(pick.settle(g));           // the furni guess is dropped
        assertEquals(List.of("5,6"), got);
    }

    @Test
    void aFurniClickWithoutAWalkFallsBackToItsSquare() {
        pick.await((x, y) -> got.add(x + "," + y));
        long g = pick.hint(4, 4);
        assertTrue(pick.waiting());
        assertTrue(pick.settle(g));
        assertEquals(List.of("4,4"), got);
        assertFalse(pick.waiting());
    }

    @Test
    void anOldGuessDoesNotAnswerANewWait() {
        pick.await((x, y) -> got.add("a" + x));
        long g = pick.hint(1, 1);
        pick.await((x, y) -> got.add("b" + x));
        assertFalse(pick.settle(g));
        assertTrue(pick.offer(2, 2));
        assertEquals(List.of("b2"), got);
    }

    @Test
    void nothingWaitingTakesNothing() {
        assertEquals(-1, pick.hint(1, 1));
        assertFalse(pick.offer(1, 1));
    }
}
