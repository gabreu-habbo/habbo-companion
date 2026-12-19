package extension.tools;

import extension.tools.presetconfig.furni.PresetFurni;
import gearth.extensions.parsers.HPoint;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MoveOrderTest {

    static PresetFurni f(int id, String cls, int x, int y, double z) {
        return new PresetFurni(id, cls, new HPoint(x, y, z), 0, null);
    }

    static List<Integer> ids(List<PresetFurni> l) { return l.stream().map(PresetFurni::getFurniId).toList(); }

    static final Map<String, int[]> SIZES = Map.of("floor2x2", new int[]{2, 2}, "block", new int[]{1, 1});

    static int[] size(PresetFurni p) { return SIZES.getOrDefault(p.getClassName(), new int[]{1, 1}); }

    @Test
    void aBigFurniGoesBeforeAnythingHigherOnItsOtherSquares() {
        // the big floor at 1,1 covers 1..2 x 1..2; the one at 0,1 covers 0..1 x 1..2 and sits higher on top of it
        PresetFurni big = f(1, "floor2x2", 1, 1, 0.0), higher = f(2, "floor2x2", 0, 1, 0.5);
        assertEquals(List.of(1, 2), ids(GPresetImporter.moveOrder(List.of(higher, big), MoveOrderTest::size, new int[]{1, 1})));
    }

    @Test
    void aTileBigEnoughLeavesTheStackOrderAlone() {
        PresetFurni big = f(1, "floor2x2", 1, 1, 0.0), higher = f(2, "floor2x2", 0, 1, 0.5);
        assertEquals(List.of(2, 1), ids(GPresetImporter.moveOrder(List.of(higher, big), MoveOrderTest::size, new int[]{2, 2})));
    }

    @Test
    void aBlockOnTheOtherSquareOfABigFurniWaitsForIt() {
        PresetFurni big = f(1, "floor2x2", 3, 3, 0.0), block = f(2, "block", 4, 3, 0.0), top = f(3, "block", 4, 3, 1.0);
        // the big floor first; then the preset's own order (the stack tile gives each its height)
        assertEquals(List.of(1, 3, 2), ids(GPresetImporter.moveOrder(List.of(top, block, big), MoveOrderTest::size, new int[]{1, 1})));
    }

    @Test
    void twoBigFurniOnEachOtherAtTheSameHeightStillAllGo() {
        PresetFurni a = f(1, "floor2x2", 2, 2, 0.0), b = f(2, "floor2x2", 2, 2, 0.0);
        List<Integer> out = ids(GPresetImporter.moveOrder(List.of(a, b), MoveOrderTest::size, new int[]{1, 1}));
        assertEquals(2, out.size());
        assertTrue(out.containsAll(List.of(1, 2)));
    }
}
