package gbuild.ghost;

import gbuild.ghost.GhostValidator.Check;
import gbuild.ghost.GhostValidator.Result;
import gbuild.move.MovePlanner.PacketStep;
import gbuild.move.StackTiles;
import gbuild.move.MovePlanner.Plan;
import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;

import java.util.*;

/**
 * Alocar: the packets that put each real furni where its ghost piece is, through the stack tile (tile to the spot,
 * stack height = piece height, furni onto it; the tile goes back at the end). Red pieces are left out. Pure.
 */
public final class PlacePlanner {

    public static final String NO_TILE = "Para alocar é preciso uma lajota no quarto (ou escolha uma).";

    private PlacePlanner() {}

    /** Every piece taken as 1x1 (tests). */
    public static Plan plan(GhostBlock b, Map<Integer, Result> checks, RoomModel room, int stackTileId) {
        return plan(b, checks, room, stackTileId, t -> new int[]{1, 1});
    }

    /** {@code dims}: each furni type's {width, length}, so the tile can lie under all of a piece. */
    public static Plan plan(GhostBlock b, Map<Integer, Result> checks, RoomModel room, int stackTileId,
                            java.util.function.IntFunction<int[]> dims) {
        Optional<FloorFurni> tile = stackTileId < 0 ? Optional.empty() : room.floor(stackTileId);
        if (tile.isEmpty()) return new Plan(List.of(), Map.of(), Map.of(), NO_TILE);

        List<GhostPiece> todo = new ArrayList<>();
        for (GhostPiece p : b.pieces()) {
            Result r = checks.get(p.realId());
            if (r == null || r.check() != Check.BLOCKED) todo.add(p);
        }
        // one whole stack at a time, bottom first, so a wired stack is never left half built
        todo.sort(Comparator.<GhostPiece>comparingInt(p -> p.x() + p.y()).thenComparingInt(GhostPiece::x)
                .thenComparingInt(GhostPiece::y).thenComparingDouble(GhostPiece::z));

        List<PacketStep> steps = new ArrayList<>();
        Map<Integer, FloorFurni> targets = new LinkedHashMap<>();
        for (GhostPiece p : todo) {
            // the tile lies the way that covers every square of the piece (the 1x2 one turns for a piece along y)
            Footprint fp = Footprint.of(p.x(), p.y(), p.dir(), dims.apply(p.typeId()));
            int tileRot = StackTiles.turnToCover(tile.get().typeId(), fp.w(), fp.h());
            Footprint tf = Footprint.of(0, 0, tileRot, StackTiles.dims(tile.get().typeId()));
            int[] at = tileSpot(room, p.x(), p.y(), fp.w(), fp.h(), tf.w(), tf.h());
            steps.add(new PacketStep("MoveObject", List.of(stackTileId, at[0], at[1], tileRot)));
            steps.add(new PacketStep("SetCustomStackingHeight", List.of(stackTileId, (int) Math.round(p.z() * 100))));
            steps.add(new PacketStep("MoveObject", List.of(p.realId(), p.x(), p.y(), p.dir())));
            targets.put(p.realId(), new FloorFurni(p.realId(), p.typeId(), p.x(), p.y(), p.z(), p.dir()));
        }
        if (!todo.isEmpty()) {
            FloorFurni t = tile.get();
            steps.add(new PacketStep("MoveObject", List.of(stackTileId, t.x(), t.y(), t.rot())));
            steps.add(new PacketStep("SetCustomStackingHeight", List.of(stackTileId, 0)));
        }
        return new Plan(steps, targets, Map.of(), null);
    }

    /**
     * Where a tw x th stack tile goes to lie under a w x h piece rooted on (x, y): its corner on the piece's square
     * when the whole tile fits on the floor there, else the nearest spot that still covers the piece and is all floor
     * (never the door square, and on the piece's floor level when it can). The game refuses a tile hanging off the
     * floor, and then the furni would go without it.
     */
    static int[] tileSpot(RoomModel room, int x, int y, int w, int h, int tw, int th) {
        if (tw < w || th < h) return new int[]{x, y};
        int[] door = room.door();
        int level = room.floorLevel(x, y);
        int[] anyLevel = null;
        int best = Integer.MAX_VALUE;
        int[] found = null;
        for (int oy = y; oy >= y - (th - h); oy--)
            for (int ox = x; ox >= x - (tw - w); ox--) {
                int cost = (x - ox) + (y - oy);
                if (cost >= best) continue;
                boolean onFloor = true, sameLevel = true;
                for (int i = 0; i < tw && onFloor; i++)
                    for (int j = 0; j < th && onFloor; j++) {
                        int l = room.floorLevel(ox + i, oy + j);
                        if (l < 0 || (door != null && door[0] == ox + i && door[1] == oy + j)) onFloor = false;
                        else if (l != level) sameLevel = false;
                    }
                if (!onFloor) continue;
                if (sameLevel) { best = cost; found = new int[]{ox, oy}; }
                else if (anyLevel == null) anyLevel = new int[]{ox, oy};
            }
        return found != null ? found : anyLevel != null ? anyLevel : new int[]{x, y};
    }

    /** Real ids of the red pieces, which Alocar leaves where they are. */
    public static List<Integer> cut(Map<Integer, Result> checks) {
        List<Integer> out = new ArrayList<>();
        for (Map.Entry<Integer, Result> e : checks.entrySet())
            if (e.getValue().check() == Check.BLOCKED) out.add(e.getKey());
        Collections.sort(out);
        return out;
    }
}
