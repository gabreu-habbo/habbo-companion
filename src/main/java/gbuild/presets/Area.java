package gbuild.presets;

import gbuild.ghost.Footprint;
import gbuild.ghost.FurniSizes;
import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;

import java.util.LinkedHashSet;
import java.util.Set;

/** Exportar → Área: the floor furni with at least one tile inside the rectangle of two clicked corners. */
public final class Area {

    private Area() {}

    public static Set<Integer> floorIds(RoomModel room, FurniSizes sizes, int x1, int y1, int x2, int y2) {
        int ax = Math.min(x1, x2), bx = Math.max(x1, x2), ay = Math.min(y1, y2), by = Math.max(y1, y2);
        Set<Integer> out = new LinkedHashSet<>();
        for (FloorFurni f : room.floor())
            for (int[] t : Footprint.of(f.x(), f.y(), f.rot(), sizes.dims(f.typeId())).tiles())
                if (t[0] >= ax && t[0] <= bx && t[1] >= ay && t[1] <= by) { out.add(f.id()); break; }
        return out;
    }
}
