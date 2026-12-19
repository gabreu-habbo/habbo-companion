package gbuild.fill;

import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.furni.PresetFurni;
import extension.tools.presetconfig.wired.PresetWireds;
import gbuild.ghost.Footprint;
import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;
import gearth.extensions.parsers.HPoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Preencher: a floor furni repeated over an area, as a preset the ghost shows and the importer places. */
public final class Fill {

    private Fill() {}

    /**
     * Where the copies go to cover the rectangle between two corners (any order): side by side by the piece's size
     * ({@code dims} as in the furnidata, turned with {@code rot}), from the low corner, row by row. A piece is left
     * out when any of its squares is outside the area or not floor, or when the same furni (type and rotation)
     * already stands there.
     */
    public static List<int[]> roots(RoomModel room, int typeId, int rot, int[] dims, int x1, int y1, int x2, int y2) {
        int lx = Math.min(x1, x2), hx = Math.max(x1, x2), ly = Math.min(y1, y2), hy = Math.max(y1, y2);
        Footprint size = Footprint.of(0, 0, rot, dims);
        int w = Math.max(1, size.w()), l = Math.max(1, size.h());
        List<int[]> out = new ArrayList<>();
        for (int y = ly; y + l - 1 <= hy; y += l)
            for (int x = lx; x + w - 1 <= hx; x += w) {
                if (!onFloor(room, x, y, w, l) || already(room, typeId, rot, x, y)) continue;
                out.add(new int[]{x, y});
            }
        return out;
    }

    private static boolean onFloor(RoomModel room, int x, int y, int w, int l) {
        for (int dy = 0; dy < l; dy++)
            for (int dx = 0; dx < w; dx++)
                if (room.floorLevel(x + dx, y + dy) < 0) return false;
        return true;
    }

    private static boolean already(RoomModel room, int typeId, int rot, int x, int y) {
        for (FloorFurni f : room.at(x, y)) if (f.typeId() == typeId && f.rot() == rot) return true;
        return false;
    }

    /** The copies as a preset with no wireds: its corner is the lowest root, each at {@code z} over the floor. */
    public static PresetConfig preset(String cls, int rot, double z, List<int[]> roots) {
        int mx = Integer.MAX_VALUE, my = Integer.MAX_VALUE;
        for (int[] t : roots) { mx = Math.min(mx, t[0]); my = Math.min(my, t[1]); }
        List<PresetFurni> furni = new ArrayList<>();
        int id = 1;
        for (int[] t : roots) {
            PresetFurni f = new PresetFurni(id, cls, new HPoint(t[0] - mx, t[1] - my, z), rot, null);
            f.setFurniName(cls + "_" + id);
            furni.add(f);
            id++;
        }
        PresetWireds none = new PresetWireds(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                new ArrayList<>(), new ArrayList<>(), new HashMap<>());
        return new PresetConfig(furni, none, new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    }
}
