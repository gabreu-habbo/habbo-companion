package gbuild.undo;

import gbuild.room.FloorFurni;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UndoHistoryTest {

    static UndoEntry entry(int n) {
        return new UndoEntry("Alocar " + n, List.of(new FloorFurni(n, 5, n, 0, 0, 0)));
    }

    @Test
    void keepsTheLastTenNewestFirst() {
        UndoHistory h = new UndoHistory();
        for (int i = 1; i <= 12; i++) h.push(entry(i));
        assertEquals(10, h.size());
        assertEquals("Alocar 12", h.pop().orElseThrow().label());
        assertEquals("Alocar 11", h.pop().orElseThrow().label());
        assertEquals(8, h.size());
    }

    @Test
    void emptyPopsNothing() {
        UndoHistory h = new UndoHistory();
        assertTrue(h.pop().isEmpty());
        h.push(entry(1));
        h.clear();
        assertEquals(0, h.size());
    }
}
