package gbuild.copy;

import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.binding.PresetWiredFurniBinding;
import extension.tools.presetconfig.furni.PresetFurni;
import extension.tools.presetconfig.wired.PresetWiredBase;
import extension.tools.presetconfig.wired.PresetWireds;
import gbuild.ghost.GhostBlock;
import gbuild.ghost.GhostPiece;
import gearth.extensions.parsers.HPoint;

import java.util.*;

/**
 * Puts a preset exported from the selection at the ghost: each furni where its ghost piece is (height absolute,
 * direction of the piece), red pieces cut, and wired bindings turned with the block. Pure: no packets.
 */
public final class CopyTransform {

    public record Result(PresetConfig cfg, HPoint root, List<String> warnings) {}

    /** Wired that keep a square of the room in their options: the copy keeps the old square. */
    static final Set<String> AREA = Set.of("wf_slc_furni_area", "wf_slc_users_area");
    /** Wired that keep a direction: after a turn the direction is the old one. */
    static final Set<String> DIRECTION = Set.of("wf_act_move_rotate", "wf_act_move_to_dir", "wf_act_move_rotate_user",
            "wf_cnd_actor_dir", "wf_xtra_rotate_to_dir");

    private CopyTransform() {}

    /**
     * @param cfg     the preset from exportIds (its sourceIds map preset ids to the selected furni)
     * @param now     the ghost where the copy goes
     * @param start   the ghost at the selection (the originals' spots)
     * @param skipped real ids of red pieces: not copied, links to them dropped
     */
    public static Result apply(PresetConfig cfg, GhostBlock now, GhostBlock start, Set<Integer> skipped) {
        Map<Integer, Integer> source = cfg.getSourceIds();
        PresetConfig out = new PresetConfig(cfg.toJsonObject());
        out.setSourceIds(source);
        out.setExternalIds(cfg.getExternalIds());

        // which preset furni are copied
        Set<Integer> cut = new HashSet<>();
        Map<Integer, GhostPiece> to = new HashMap<>(), from = new HashMap<>();
        for (PresetFurni f : out.getFurniture()) {
            Integer real = source.get(f.getFurniId());
            Optional<GhostPiece> g = real == null ? Optional.empty() : now.byRealId(real);
            Optional<GhostPiece> o = real == null ? Optional.empty() : start.byRealId(real);
            if (real == null || skipped.contains(real) || g.isEmpty() || o.isEmpty()) cut.add(f.getFurniId());
            else { to.put(f.getFurniId(), g.get()); from.put(f.getFurniId(), o.get()); }
        }
        cutFurni(out, cut);

        int rootX = Integer.MAX_VALUE, rootY = Integer.MAX_VALUE;
        for (GhostPiece g : to.values()) { rootX = Math.min(rootX, g.x()); rootY = Math.min(rootY, g.y()); }
        if (to.isEmpty()) { rootX = 0; rootY = 0; }
        HPoint root = new HPoint(rootX, rootY);

        // the block's own orientation (start is never turned): a furni that cannot turn would hide it

        // bindings, from the furni's spot in the preset before it moves
        Map<Integer, PresetFurni> byId = new HashMap<>();
        for (PresetFurni f : out.getFurniture()) byId.put(f.getFurniId(), f);
        for (PresetWiredFurniBinding b : out.getBindings()) {
            PresetFurni f = byId.get(b.getFurniId());
            GhostPiece g = to.get(b.getFurniId());
            if (f == null || g == null) continue;
            HPoint o = f.getLocation();
            if (b.getLocation() != null) {
                int[] d = now.mapOffset(b.getLocation().getX() - o.getX(), b.getLocation().getY() - o.getY());
                b.setLocation(new HPoint(g.x() - rootX + d[0], g.y() - rootY + d[1]));
            }
            if (b.getRotation() != null) b.setRotation(now.mapDir(b.getRotation()));
            if (b.getAltitude() != null) b.setAltitude(b.getAltitude() + (int) Math.round((g.z() - o.getZ()) * 100));
        }

        for (PresetFurni f : out.getFurniture()) {
            GhostPiece g = to.get(f.getFurniId());
            f.setLocation(new HPoint(g.x() - rootX, g.y() - rootY, g.z()));
            f.setRotation(g.dir());
        }

        List<String> warnings = new ArrayList<>();
        List<PresetFurni> sorted = new ArrayList<>(out.getFurniture());
        sorted.sort(Comparator.comparingInt(PresetFurni::getFurniId));
        for (PresetFurni f : sorted) {
            String cls = f.getClassName();
            int shown = source.getOrDefault(f.getFurniId(), f.getFurniId()); // the original's id: the user can find it
            if (AREA.contains(cls))
                warnings.add("wired " + shown + " (" + cls + "): marque a área de novo");
            else if (!now.straight() && DIRECTION.contains(cls))
                warnings.add("wired " + shown + " (" + cls + "): direção pode precisar de ajuste");
        }
        return new Result(out, root, warnings);
    }

    private static void cutFurni(PresetConfig c, Set<Integer> cut) {
        if (cut.isEmpty()) return;
        c.getFurniture().removeIf(f -> cut.contains(f.getFurniId()));
        c.setBindings(new ArrayList<>(c.getBindings().stream()
                .filter(b -> !cut.contains(b.getFurniId()) && !cut.contains(b.getWiredId())).toList()));
        c.getAdsBackgrounds().removeIf(a -> cut.contains(a.getFurniId()));
        c.getRecolorables().removeIf(r -> cut.contains(r.getFurniId()));
        PresetWireds w = c.getPresetWireds();
        w.setConditions(keep(w.getConditions(), cut));
        w.setEffects(keep(w.getEffects(), cut));
        w.setTriggers(keep(w.getTriggers(), cut));
        w.setAddons(keep(w.getAddons(), cut));
        w.setSelectors(keep(w.getSelectors(), cut));
        w.setVariables(keep(w.getVariables(), cut));
    }

    /** Wireds that stay, with their furni lists minus the cut ones (a link to a furni not copied is lost). */
    private static <T extends PresetWiredBase> List<T> keep(List<T> wireds, Set<Integer> cut) {
        List<T> out = new ArrayList<>();
        for (T w : wireds) {
            if (cut.contains(w.getWiredId())) continue;
            w.setItems(new ArrayList<>(w.getItems().stream().filter(i -> !cut.contains(i)).toList()));
            w.setSecondItems(new ArrayList<>(w.getSecondItems().stream().filter(i -> !cut.contains(i)).toList()));
            out.add(w);
        }
        return out;
    }
}
