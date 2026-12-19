package gbuild.move;

import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;

import java.util.Map;

/** Stack tiles ("lajotas", tile_stackmagic*) by furnidata type id (habbo.com.br) and their size. */
public final class StackTiles {

    public static final int SMALL = 4853;
    private static final Map<Integer, Integer> SIZE = Map.of(
            SMALL, 1,          // tile_stackmagic 1x1
            4930, 2,           // tile_stackmagic1 2x1
            4931, 2,           // tile_stackmagic2 2x2
            11854, 4,          // tile_stackmagic4x4
            11853, 6,          // tile_stackmagic6x6
            11855, 8);         // tile_stackmagic8x8

    private StackTiles() {}

    public static boolean isStackTile(int typeId) { return SIZE.containsKey(typeId); }

    /** {width along x, length along y} of a stack tile at rotation 0; {0,0} if the type is not one. */
    public static int[] dims(int typeId) {
        return switch (typeId) {
            case SMALL -> new int[]{1, 1};
            case 4930 -> new int[]{2, 1};
            case 4931 -> new int[]{2, 2};
            case 11854 -> new int[]{4, 4};
            case 11853 -> new int[]{6, 6};
            case 11855 -> new int[]{8, 8};
            default -> new int[]{0, 0};
        };
    }

    /**
     * The smallest stack tile (by area) that covers a needW x needH piece at rotation 0, leaving out {@code exclude};
     * if none covers it, the biggest of the rest; -1 if none.
     */
    public static int find(RoomModel room, int needW, int needH, java.util.Set<Integer> exclude) {
        FloorFurni fit = null, biggest = null;
        for (FloorFurni f : room.floor()) {
            if (!isStackTile(f.typeId()) || exclude.contains(f.id())) continue;
            int[] d = dims(f.typeId());
            int area = d[0] * d[1];
            if (d[0] >= needW && d[1] >= needH && (fit == null || area < area(fit))) fit = f;
            if (biggest == null || area > area(biggest)) biggest = f;
        }
        FloorFurni best = fit != null ? fit : biggest;
        return best == null ? -1 : best.id();
    }

    private static int area(FloorFurni f) { int[] d = dims(f.typeId()); return d[0] * d[1]; }

    /** "1x1", "1x2", "2x2", "4x4", "6x6", "8x8"; "?" if the type is not a stack tile. */
    public static String label(int typeId) {
        return switch (typeId) {
            case SMALL -> "1x1";
            case 4930 -> "1x2";
            case 4931 -> "2x2";
            case 11854 -> "4x4";
            case 11853 -> "6x6";
            case 11855 -> "8x8";
            default -> "?";
        };
    }

    /** Side of the stack tile in tiles (largest side), 0 if the type is not a stack tile. */
    public static int size(int typeId) { return SIZE.getOrDefault(typeId, 0); }

    /** The smallest stack tile whose side is at least {@code minSize}; if none is that big, the biggest one; -1 if none. */
    public static int find(RoomModel room, int minSize) {
        FloorFurni fit = null, biggest = null;
        for (FloorFurni f : room.floor()) {
            if (!isStackTile(f.typeId())) continue;
            int s = SIZE.get(f.typeId());
            if (s >= minSize && (fit == null || s < SIZE.get(fit.typeId()))) fit = f;
            if (biggest == null || s > SIZE.get(biggest.typeId())) biggest = f;
        }
        FloorFurni best = fit != null ? fit : biggest;
        return best == null ? -1 : best.id();
    }

    /** The smallest stack tile in the room, or -1. */
    public static int find(RoomModel room) {
        FloorFurni best = null;
        for (FloorFurni f : room.floor()) {
            if (!isStackTile(f.typeId())) continue;
            if (best == null || SIZE.get(f.typeId()) < SIZE.get(best.typeId())) best = f;
        }
        return best == null ? -1 : best.id();
    }
}
