package gbuild.fill;

import extension.tools.presetconfig.PresetConfig;
import gbuild.presets.PresetGhost;
import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;
import gearth.extensions.parsers.HPoint;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FillTest {

    static RoomModel room(String plan) {
        RoomModel r = new RoomModel();
        r.setFloorPlan(plan);
        return r;
    }

    static List<String> keys(List<int[]> roots) { return roots.stream().map(t -> t[0] + "," + t[1]).toList(); }

    @Test
    void theAreaIsTiledByThePieceSizeFromItsLowCorner() {
        RoomModel r = room("000000\r000000\r000000\r000000\r");
        assertEquals(12, Fill.roots(r, 50, 0, new int[]{2, 1}, 0, 0, 5, 3).size());
        assertEquals(List.of("0,0", "2,0", "4,0"), keys(Fill.roots(r, 50, 0, new int[]{2, 1}, 5, 0, 0, 0)));
        // turned to the side the piece is 1 wide and 2 long
        assertEquals(List.of("0,0", "1,0", "0,2", "1,2"), keys(Fill.roots(r, 50, 2, new int[]{2, 1}, 0, 0, 1, 3)));
    }

    @Test
    void piecesThatWouldNotFitWholeInsideAreLeftOut() {
        RoomModel r = room("000000\r");
        assertEquals(List.of("0,0", "2,0"), keys(Fill.roots(r, 50, 0, new int[]{2, 1}, 0, 0, 4, 0)));
    }

    @Test
    void noPieceOverAHoleOrWhereTheSameFloorAlreadyIs() {
        RoomModel r = room("0x000\r");
        r.putFloor(new FloorFurni(9, 50, 3, 0, 0, 0));                 // the same floor already there
        r.putFloor(new FloorFurni(8, 60, 4, 0, 0, 0));                 // another furni: the floor goes under it
        assertEquals(List.of("0,0", "2,0", "4,0"), keys(Fill.roots(r, 50, 0, new int[]{1, 1}, 0, 0, 4, 0)));
    }

    @Test
    void theFillIsAPresetTheGhostShowsAtTheRoots() {
        RoomModel r = room("0000\r0000\r");
        List<int[]> roots = List.of(new int[]{1, 0}, new int[]{3, 0}, new int[]{1, 1});
        PresetConfig cfg = Fill.preset("floor_tile", 2, 0.5, roots);
        PresetGhost g = PresetGhost.of(cfg, new HPoint(1, 0), r, c -> c.equals("floor_tile") ? 50 : null);
        assertEquals(List.of("1,0", "3,0", "1,1"), g.pieces().stream().map(p -> p.x() + "," + p.y()).toList());
        assertTrue(g.pieces().stream().allMatch(p -> p.typeId() == 50 && p.rot() == 2 && p.z() == 0.5));
        assertTrue(cfg.getPresetWireds().getEffects().isEmpty());
    }
}
