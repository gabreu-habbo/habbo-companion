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

    private static volatile java.util.function.IntFunction<String> classOf = t -> null;
    private static volatile java.util.function.IntFunction<int[]> dimsOf = t -> new int[]{1, 1};

    /**
     * The hotel's furnidata (type id → class name, and size): with it every stack tile counts, by its class name
     * ("tile_stackmagic…", coloured ones too), not only the ids above. Null: only the ids above.
     */
    public static void setFurniData(java.util.function.IntFunction<String> classOf, java.util.function.IntFunction<int[]> dimsOf) {
        StackTiles.classOf = classOf == null ? t -> null : classOf;
        StackTiles.dimsOf = dimsOf == null ? t -> new int[]{1, 1} : dimsOf;
    }

    private static boolean namedTile(int typeId) {
        String c = classOf.apply(typeId);
        return c != null && c.toLowerCase(java.util.Locale.ROOT).startsWith("tile_stackmagic");
    }

    public static boolean isStackTile(int typeId) { return SIZE.containsKey(typeId) || namedTile(typeId); }

    /** {width along x, length along y} of a stack tile at rotation 0; {0,0} if the type is not one. */
    public static int[] dims(int typeId) {
        return switch (typeId) {
            case SMALL -> new int[]{1, 1};
            case 4930 -> new int[]{2, 1};
            case 4931 -> new int[]{2, 2};
            case 11854 -> new int[]{4, 4};
            case 11853 -> new int[]{6, 6};
            case 11855 -> new int[]{8, 8};
            default -> namedTile(typeId) ? dimsOf.apply(typeId) : new int[]{0, 0};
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

    /**
     * The rotation (0 or 2) that makes this stack tile cover a w x h piece from its root: 2 when only turned it covers
     * it (the 1x2 tile under a piece running along y), else 0.
     */
    public static int turnToCover(int tileType, int w, int h) {
        int[] d = dims(tileType);
        boolean straight = d[0] >= w && d[1] >= h, turned = d[1] >= w && d[0] >= h;
        return !straight && turned ? 2 : 0;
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
            default -> {
                if (!namedTile(typeId)) yield "?";
                int[] d = dims(typeId);
                yield Math.min(d[0], d[1]) + "x" + Math.max(d[0], d[1]);
            }
        };
    }

    /** Side of the stack tile in tiles (largest side), 0 if the type is not a stack tile. */
    public static int size(int typeId) {
        if (SIZE.containsKey(typeId)) return SIZE.get(typeId);
        int[] d = dims(typeId);
        return Math.max(d[0], d[1]);
    }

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
