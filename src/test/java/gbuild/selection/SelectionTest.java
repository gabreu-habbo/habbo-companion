package gbuild.selection;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SelectionTest {

    @Test
    void toggleFloorTwiceEmptiesAndEmitsTwoDiffs() {
        Selection sel = new Selection();
        List<Selection.SelectionDiff> diffs = new ArrayList<>();
        sel.addListener(diffs::add);

        sel.toggleFloor(5);
        assertEquals(Set.of(5), sel.floorIds());
        sel.toggleFloor(5);
        assertTrue(sel.floorIds().isEmpty());

        assertEquals(2, diffs.size());
        assertEquals(Set.of(5), diffs.get(0).addedFloor());
        assertEquals(Set.of(5), diffs.get(1).removedFloor());
    }

    @Test
    void setFloorReportsOnlyChangesAndBumpsVersion() {
        Selection sel = new Selection();
        sel.setFloor(Set.of(1, 2));
        long v = sel.version();
        List<Selection.SelectionDiff> diffs = new ArrayList<>();
        sel.addListener(diffs::add);

        sel.setFloor(Set.of(2, 3));

        assertEquals(Set.of(3), diffs.get(0).addedFloor());
        assertEquals(Set.of(1), diffs.get(0).removedFloor());
        assertTrue(sel.version() > v);
    }

    @Test
    void clearRemovesFloorAndWall() {
        Selection sel = new Selection();
        sel.toggleFloor(1);
        sel.toggleWall(9);
        List<Selection.SelectionDiff> diffs = new ArrayList<>();
        sel.addListener(diffs::add);

        sel.clear();

        assertTrue(sel.floorIds().isEmpty());
        assertTrue(sel.wallIds().isEmpty());
        assertEquals(Set.of(1), diffs.get(0).removedFloor());
        assertEquals(Set.of(9), diffs.get(0).removedWall());
    }

    @Test
    void clearOnEmptySelectionEmitsNothing() {
        Selection sel = new Selection();
        List<Selection.SelectionDiff> diffs = new ArrayList<>();
        sel.addListener(diffs::add);
        sel.clear();
        assertTrue(diffs.isEmpty());
    }
}
