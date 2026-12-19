package gbuild.presets;

import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.furni.PresetFurni;
import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;
import gearth.extensions.parsers.HFloorItem;
import gearth.extensions.parsers.HPoint;
import gearth.protocol.HPacket;

import java.util.*;
import java.util.function.Function;

/**
 * A preset as ghost pieces: each furni at root + its spot, its height over the lowest floor under the preset (as the
 * G-Presets importer does), with a fake id (−preset id) so it never matches a room furni. {@code cfg} is a copy whose
 * sourceIds map preset id → fake id, ready for CopyTransform. Furni the furnidata does not know are left out.
 */
public record PresetGhost(List<FloorFurni> pieces, Map<Integer, HFloorItem> sources, List<String> skipped, PresetConfig cfg) {

    public static PresetGhost of(PresetConfig preset, HPoint root, RoomModel room, Function<String, Integer> typeOf) {
        PresetConfig cfg = new PresetConfig(preset.toJsonObject());
        List<PresetFurni> furni = new ArrayList<>(cfg.getFurniture());
        furni.sort(Comparator.comparingInt(PresetFurni::getFurniId));
        int maxX = 0, maxY = 0;
        for (PresetFurni f : furni) { maxX = Math.max(maxX, f.getLocation().getX()); maxY = Math.max(maxY, f.getLocation().getY()); }
        int base = lowest(room, root.getX(), root.getY(), maxX, maxY);

        List<FloorFurni> pieces = new ArrayList<>();
        Map<Integer, HFloorItem> sources = new LinkedHashMap<>();
        List<String> skipped = new ArrayList<>();
        Map<Integer, Integer> ids = new HashMap<>();
        for (PresetFurni f : furni) {
            Integer type = typeOf.apply(f.getClassName());
            if (type == null) { skipped.add(f.getClassName()); continue; }
            int id = -f.getFurniId();
            HPoint l = f.getLocation();
            double z = Math.round((l.getZ() + base) * 100) / 100.0;
            pieces.add(new FloorFurni(id, type, root.getX() + l.getX(), root.getY() + l.getY(), z, f.getRotation()));
            sources.put(id, source(id, type, f.getState()));
            ids.put(f.getFurniId(), id);
        }
        cfg.setSourceIds(ids);
        return new PresetGhost(pieces, sources, skipped, cfg);
    }

    /** Lowest floor level in the preset's rectangle at root; 0 when there is no floor there. */
    static int lowest(RoomModel room, int x0, int y0, int dx, int dy) {
        int low = Integer.MAX_VALUE;
        for (int x = x0; x <= x0 + dx; x++)
            for (int y = y0; y <= y0 + dy; y++) {
                int l = room.floorLevel(x, y);
                if (l >= 0 && l < low) low = l;
            }
        return low == Integer.MAX_VALUE ? 0 : low;
    }

    /** A furni the client can draw: type + state, nothing else (the ghost only needs the picture). */
    public static HFloorItem source(int id, int typeId, String state) {
        HPacket p = new HPacket(0);
        p.appendInt(id); p.appendInt(typeId); p.appendInt(0); p.appendInt(0); p.appendInt(0);
        p.appendString("0.0"); p.appendString("0.0");
        p.appendInt(0); p.appendInt(0); p.appendString(state == null || state.isEmpty() ? "0" : state);
        p.appendInt(-1); p.appendInt(0); p.appendInt(0);
        return new HFloorItem(p);
    }
}
