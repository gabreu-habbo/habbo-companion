package gbuild.ghost;

import gbuild.move.HeightPlanner;
import gbuild.move.StackTiles;
import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;

import java.util.*;

/**
 * Says, for each ghost piece, whether its real furni can go there: OK (grey), OVERLAP (blue: inside another furni,
 * only a warning) or BLOCKED (red: cut from Alocar). Pure: reads the room, sends nothing.
 */
public final class GhostValidator {

    public enum Check { OK, OVERLAP, BLOCKED }

    public record Result(Check check, String why) {
        static final Result OK = new Result(Check.OK, "");
    }

    public static final String TOO_HIGH = "ficaria mais alto: lajota pequena para este mobi";
    private static final double EPS = 1e-9, MIN_HEIGHT = 0.01;

    private GhostValidator() {}

    /** @param ignoreIds furni that never count as obstacles: the selection and the stack tile. */
    public static Map<Integer, Result> check(GhostBlock b, RoomModel room, FurniSizes sizes, Set<Integer> ignoreIds,
                                             int stackTileId) {
        return check(b, room, sizes, ignoreIds, stackTileId, true);
    }

    /** @param startIsFree false for a copy: at its start the block sits on its own originals. */
    public static Map<Integer, Result> check(GhostBlock b, RoomModel room, FurniSizes sizes, Set<Integer> ignoreIds,
                                             int stackTileId, boolean startIsFree) {
        Map<Integer, Result> out = new LinkedHashMap<>();
        if (startIsFree && b.atStart()) {
            for (GhostPiece p : b.pieces()) out.put(p.realId(), Result.OK);
            return out;
        }
        List<FloorFurni> others = new ArrayList<>();
        for (FloorFurni f : room.floor()) if (!ignoreIds.contains(f.id())) others.add(f);
        int[] tileDims = room.floor(stackTileId).map(f -> StackTiles.dims(f.typeId())).orElse(new int[]{1, 1});
        for (GhostPiece p : b.pieces()) out.put(p.realId(), one(p, room, sizes, others, tileDims));
        return out;
    }

    private static Result one(GhostPiece p, RoomModel room, FurniSizes sizes, List<FloorFurni> others, int[] tileDims) {
        Footprint fp = Footprint.of(p.x(), p.y(), p.dir(), sizes.dims(p.typeId()));
        for (int[] t : fp.tiles())
            if (room.floorLevel(t[0], t[1]) < 0) return new Result(Check.BLOCKED, "fora do piso");
        if (p.z() < room.floorLevel(p.x(), p.y()) - EPS) return new Result(Check.BLOCKED, "abaixo do chão");
        if (p.z() > HeightPlanner.MAX_Z + EPS) return new Result(Check.BLOCKED, "passa da altura máxima");

        Footprint tile = Footprint.of(p.x(), p.y(), 0, tileDims); // Alocar puts the tile at the piece, rotation 0
        if (fp.w() > tile.w() || fp.h() > tile.h()) {
            for (int[] t : fp.tiles()) {
                if (tile.contains(t[0], t[1])) continue; // under the stack tile
                double top = room.floorLevel(t[0], t[1]);
                for (FloorFurni o : others)
                    if (footprint(o, sizes).contains(t[0], t[1])) top = Math.max(top, o.z() + room.sizeZ(o.id()));
                if (top > p.z() + EPS) return new Result(Check.BLOCKED, TOO_HIGH);
            }
        }

        double lo = p.z(), hi = p.z() + Math.max(room.sizeZ(p.realId()), MIN_HEIGHT);
        for (FloorFurni o : others) {
            if (room.sizeZ(o.id()) <= EPS) continue; // flat furni (rugs, stack tiles): standing on them is normal
            double olo = o.z(), ohi = o.z() + Math.max(room.sizeZ(o.id()), MIN_HEIGHT);
            if (lo < ohi - EPS && olo < hi - EPS && shareTile(fp, footprint(o, sizes)))
                return new Result(Check.OVERLAP, "sobreposto a " + o.id());
        }
        return Result.OK;
    }

    private static Footprint footprint(FloorFurni f, FurniSizes sizes) {
        return Footprint.of(f.x(), f.y(), f.rot(), sizes.dims(f.typeId()));
    }

    private static boolean shareTile(Footprint a, Footprint b) {
        return a.x() < b.x() + b.w() && b.x() < a.x() + a.w() && a.y() < b.y() + b.h() && b.y() < a.y() + a.h();
    }
}
