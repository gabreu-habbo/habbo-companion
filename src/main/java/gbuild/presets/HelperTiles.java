package gbuild.presets;

import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.binding.PresetWiredFurniBinding;
import extension.tools.presetconfig.furni.PresetFurni;
import extension.tools.presetconfig.wired.PresetWiredBase;
import extension.tools.presetconfig.wired.PresetWireds;

import java.util.*;

/**
 * Stack tiles saved in a preset by accident: the creator's helper tile caught in the export. Placing one again
 * would put a tile under the furni and spoil where they land, so they are taken out. A tile a wired points at stays.
 */
public final class HelperTiles {

    private HelperTiles() {}

    public static boolean isStackTile(String cls) {
        return cls != null && cls.toLowerCase(Locale.ROOT).startsWith("tile_stackmagic");
    }

    /** Takes the unused stack tiles out of {@code cfg}; returns how many. */
    public static int strip(PresetConfig cfg) {
        if (cfg == null || cfg.getFurniture() == null) return 0;
        Set<Integer> used = new HashSet<>();
        if (cfg.getBindings() != null) for (PresetWiredFurniBinding b : cfg.getBindings()) used.add(b.getFurniId());
        PresetWireds w = cfg.getPresetWireds();
        if (w != null) {
            List<List<? extends PresetWiredBase>> all = Arrays.asList(w.getConditions(), w.getEffects(), w.getTriggers(),
                    w.getAddons(), w.getSelectors(), w.getVariables());
            for (List<? extends PresetWiredBase> l : all) {
                if (l == null) continue;
                for (PresetWiredBase x : l) {
                    if (x.getItems() != null) used.addAll(x.getItems());
                    if (x.getSecondItems() != null) used.addAll(x.getSecondItems());
                }
            }
        }
        int before = cfg.getFurniture().size();
        List<PresetFurni> keep = new ArrayList<>(cfg.getFurniture());
        keep.removeIf(f -> isStackTile(f.getClassName()) && !used.contains(f.getFurniId()));
        if (keep.size() != before) cfg.setFurniture(keep);
        return before - keep.size();
    }
}
