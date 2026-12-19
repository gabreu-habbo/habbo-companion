package gbuild.copy;

import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.binding.PresetWiredFurniBinding;
import extension.tools.presetconfig.furni.PresetFurni;
import extension.tools.presetconfig.wired.PresetWiredEffect;
import extension.tools.presetconfig.wired.PresetWiredSelector;
import extension.tools.presetconfig.wired.PresetWireds;
import gbuild.ghost.GhostBlock;
import gbuild.room.FloorFurni;
import gearth.extensions.parsers.HPoint;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class CopyTransformTest {

    /** Real furni 101 at (10,5) z0, 102 at (11,7) z1.5 dir 2, wired 103 at (12,5); exported from origin (10,5). */
    final List<FloorFurni> originals = List.of(
            new FloorFurni(101, 1, 10, 5, 0.0, 0),
            new FloorFurni(102, 2, 11, 7, 1.5, 2),
            new FloorFurni(103, 3, 12, 5, 0.0, 0));
    final GhostBlock start = GhostBlock.of(originals);

    final List<PresetWiredEffect> effects = new ArrayList<>();
    final List<PresetWiredSelector> selectors = new ArrayList<>();
    final List<PresetWiredFurniBinding> bindings = new ArrayList<>();

    PresetConfig cfg(String wiredClass) {
        List<PresetFurni> furni = new ArrayList<>(List.of(
                furni(1, "chair", 0, 0, 0.0, 0),
                furni(2, "table", 1, 2, 1.5, 2),
                furni(3, wiredClass, 2, 0, 0.0, 0)));
        PresetConfig c = new PresetConfig(furni,
                new PresetWireds(new ArrayList<>(), effects, new ArrayList<>(), new ArrayList<>(), selectors,
                        new ArrayList<>(), new HashMap<>()),
                bindings, new ArrayList<>(), new ArrayList<>());
        c.setSourceIds(Map.of(1, 101, 2, 102, 3, 103));
        return c;
    }

    static PresetFurni furni(int id, String cls, int x, int y, double z, int dir) {
        PresetFurni f = new PresetFurni(id, cls, new HPoint(x, y, z), dir, null);
        f.setFurniName(cls + "-" + id);
        return f;
    }

    PresetWiredEffect effect(List<Integer> items) {
        return new PresetWiredEffect(3, new ArrayList<>(List.of(0)), "", new ArrayList<>(items), new ArrayList<>(), 0,
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    }

    static PresetFurni byId(PresetConfig c, int id) {
        return c.getFurniture().stream().filter(f -> f.getFurniId() == id).findFirst().orElse(null);
    }

    @Test
    void piecesGoToTheGhostRelativeToTheNewRoot() {
        GhostBlock now = start.translate(5, 3, 0);
        CopyTransform.Result r = CopyTransform.apply(cfg("wf_act_toggle_state"), now, start, Set.of());
        assertEquals(15, r.root().getX());
        assertEquals(8, r.root().getY());
        assertEquals(0, byId(r.cfg(), 1).getLocation().getX());
        assertEquals(0, byId(r.cfg(), 1).getLocation().getY());
        assertEquals(1, byId(r.cfg(), 2).getLocation().getX());
        assertEquals(2, byId(r.cfg(), 2).getLocation().getY());
        assertEquals(2, byId(r.cfg(), 2).getRotation());
        assertEquals(List.of(), r.warnings());
    }

    @Test
    void absoluteHeightIsKept() {
        GhostBlock now = start.translate(1, 0, 2.0);
        CopyTransform.Result r = CopyTransform.apply(cfg("wf_act_toggle_state"), now, start, Set.of());
        assertEquals(3.5, byId(r.cfg(), 2).getLocation().getZ(), 1e-9);
    }

    @Test
    void redPiecesAreCutAndLinksToThemDropped() {
        effects.add(effect(List.of(1, 2)));
        CopyTransform.Result r = CopyTransform.apply(cfg("wf_act_toggle_state"), start.translate(1, 0, 0), start, Set.of(102));
        assertNull(byId(r.cfg(), 2));
        assertEquals(List.of(1), r.cfg().getPresetWireds().getEffects().get(0).getItems());
    }

    @Test
    void bindingFollowsARotatedPiece() {
        effects.add(effect(List.of(1)));
        // furni 1 bound one tile east of where it stood, facing 0
        bindings.add(new PresetWiredFurniBinding(1, 3, new HPoint(1, 0), 0, null, null));
        GhostBlock now = start.rotate(true, gbuild.ghost.FurniSizes.ones()).translate(0, 0, 0);
        CopyTransform.Result r = CopyTransform.apply(cfg("wf_act_match_to_sshot"), now, start, Set.of());
        PresetWiredFurniBinding b = r.cfg().getBindings().get(0);
        PresetFurni moved = byId(r.cfg(), 1);
        assertEquals(moved.getLocation().getX(), b.getLocation().getX());
        assertEquals(moved.getLocation().getY() + 1, b.getLocation().getY());
        assertEquals(2, b.getRotation());
    }

    @Test
    void linksOutsideTheSelectionPassThrough() {
        effects.add(effect(List.of(1, 5000)));
        PresetConfig c = cfg("wf_act_toggle_state");
        c.setExternalIds(Set.of(5000));
        CopyTransform.Result r = CopyTransform.apply(c, start.translate(4, 0, 0), start, Set.of());
        assertEquals(List.of(1, 5000), r.cfg().getPresetWireds().getEffects().get(0).getItems());
        assertEquals(Set.of(5000), r.cfg().getExternalIds());
    }

    @Test
    void areaWiredIsWarnedNotMoved() {
        selectors.add(new PresetWiredSelector(3, new ArrayList<>(List.of(10, 5, 3, 3)), "", new ArrayList<>(),
                new ArrayList<>(), false, false, new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
        CopyTransform.Result r = CopyTransform.apply(cfg("wf_slc_furni_area"), start.translate(4, 0, 0), start, Set.of());
        assertEquals(List.of(10, 5, 3, 3), r.cfg().getPresetWireds().getSelectors().get(0).getOptions());
        assertEquals(List.of("wired 103 (wf_slc_furni_area): marque a área de novo"), r.warnings());
    }

    @Test
    void directionWiredWarnedOnlyWhenRotated() {
        effects.add(effect(List.of(1)));
        assertEquals(List.of(), CopyTransform.apply(cfg("wf_act_move_rotate"), start.translate(2, 0, 0), start, Set.of()).warnings());
        assertEquals(List.of("wired 103 (wf_act_move_rotate): direção pode precisar de ajuste"),
                CopyTransform.apply(cfg("wf_act_move_rotate"), start.rotate(true, gbuild.ghost.FurniSizes.ones()), start, Set.of()).warnings());
    }

    @Test
    void theTurnComesFromTheBlockNotFromAFurniThatCannotTurn() {
        // furni drawn in one direction only keep dir 0 when the block turns: the wireds still count one quarter turn
        effects.add(effect(List.of(1)));
        gbuild.ghost.FurniTurns fixed = (type, wanted) -> 0;
        GhostBlock turned = start.rotate(true, gbuild.ghost.FurniSizes.ones(), fixed);
        assertEquals(0, turned.pieces().get(0).dir());
        assertEquals(List.of("wired 103 (wf_act_move_rotate): direção pode precisar de ajuste"),
                CopyTransform.apply(cfg("wf_act_move_rotate"), turned, start, Set.of()).warnings());
    }

    @Test
    void bindingFollowsAMirroredPieceAndWarnsAboutDirections() {
        effects.add(effect(List.of(1)));
        bindings.add(new PresetWiredFurniBinding(1, 3, new HPoint(1, 0), 2, null, null));
        GhostBlock now = start.mirror(true, gbuild.ghost.FurniSizes.ones(), gbuild.ghost.FurniTurns.any());
        CopyTransform.Result r = CopyTransform.apply(cfg("wf_act_move_rotate"), now, start, Set.of());
        PresetWiredFurniBinding b = r.cfg().getBindings().get(0);
        PresetFurni moved = byId(r.cfg(), 1);
        assertEquals(moved.getLocation().getX() - 1, b.getLocation().getX());
        assertEquals(moved.getLocation().getY(), b.getLocation().getY());
        assertEquals(6, b.getRotation());
        assertEquals(List.of("wired 103 (wf_act_move_rotate): direção pode precisar de ajuste"), r.warnings());
    }
}
