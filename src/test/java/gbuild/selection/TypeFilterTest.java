package gbuild.selection;

import gbuild.room.FloorFurni;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TypeFilterTest {

    static final Map<Integer, String> CLS = Map.of(1, "floor_tile", 2, "chair", 3, "wf_trg_says_something");

    @Test
    void excludedTypesAreLeftOutOfAnAreaOrRoomPick() {
        TypeFilter f = new TypeFilter();
        List<FloorFurni> furni = List.of(new FloorFurni(10, 1, 0, 0, 0, 0), new FloorFurni(11, 2, 1, 0, 0, 0),
                new FloorFurni(12, 1, 2, 0, 0, 0), new FloorFurni(13, 3, 3, 0, 0, 0));
        assertEquals(Set.of(10, 11, 12, 13), f.keep(furni, CLS::get));
        f.set("floor_tile", true);
        assertEquals(Set.of(11, 13), f.keep(furni, CLS::get));
        assertTrue(f.excluded("floor_tile"));
        assertFalse(f.excluded("chair"));
        f.set("floor_tile", false);
        assertTrue(f.isEmpty());
    }

    @Test
    void theListIsSavedAsOneLineAndReadBack() {
        TypeFilter f = new TypeFilter();
        f.set("chair", true);
        f.set("floor_tile", true);
        assertEquals("chair,floor_tile", f.save());
        TypeFilter back = TypeFilter.load("chair,floor_tile");
        assertEquals(Set.of("chair", "floor_tile"), back.excluded());
        assertTrue(TypeFilter.load("").isEmpty());
        assertTrue(TypeFilter.load(null).isEmpty());
    }

    @Test
    void changesAreAnnounced() {
        TypeFilter f = new TypeFilter();
        int[] calls = {0};
        f.addListener(() -> calls[0]++);
        f.set("chair", true);
        f.set("chair", true);
        f.clear();
        assertEquals(2, calls[0]);
    }
}
