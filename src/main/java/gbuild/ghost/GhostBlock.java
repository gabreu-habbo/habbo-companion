package gbuild.ghost;

import gbuild.room.FloorFurni;

import java.util.*;

/**
 * The selected furni as one rigid block that only exists on the user's screen. Immutable: every operation returns
 * the new block. Rotation is about a fixed integer pivot (the center of the pieces when the block was made, moved
 * along with the block), so four quarter turns come back to the exact start.
 */
public final class GhostBlock {

    /** Floor level of a tile (RoomModel::floorLevel fits); negative = no floor. */
    public interface FloorLevels { int level(int x, int y); }

    private final List<GhostPiece> pieces, start;
    private final int px, py;
    /**
     * How the block is turned and mirrored since the start, as a 2x2 matrix {a, b, c, d} on square offsets:
     * (dx, dy) → (a·dx + b·dy, c·dx + d·dy). Quarter turns and mirrors compose exactly, so turning back always works.
     */
    private final int[] m;

    static final int[] IDENTITY = {1, 0, 0, 1}, CLOCKWISE = {0, -1, 1, 0}, COUNTER = {0, 1, -1, 0},
            FLIP_X = {-1, 0, 0, 1}, FLIP_Y = {1, 0, 0, -1};
    /** Unit step of each direction (0 north, 2 east, 4 south, 6 west, odd ones the diagonals). */
    private static final int[][] DIRS = {{0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}};

    private GhostBlock(List<GhostPiece> pieces, List<GhostPiece> start, int px, int py) {
        this(pieces, start, px, py, IDENTITY);
    }

    private GhostBlock(List<GhostPiece> pieces, List<GhostPiece> start, int px, int py, int[] m) {
        this.pieces = List.copyOf(pieces);
        this.start = start;
        this.px = px;
        this.py = py;
        this.m = m.clone();
    }

    private static int[] times(int[] r, int[] m) {
        return new int[]{r[0] * m[0] + r[1] * m[2], r[0] * m[1] + r[1] * m[3], r[2] * m[0] + r[3] * m[2], r[2] * m[1] + r[3] * m[3]};
    }

    private static int dir(int[] m, int d) {
        int[] v = DIRS[Math.floorMod(d, 8)];
        int x = m[0] * v[0] + m[1] * v[1], y = m[2] * v[0] + m[3] * v[1];
        for (int i = 0; i < 8; i++) if (DIRS[i][0] == x && DIRS[i][1] == y) return i;
        return Math.floorMod(d, 8);
    }

    /** A square offset from the start, turned and mirrored like the block. */
    public int[] mapOffset(int dx, int dy) { return new int[]{m[0] * dx + m[1] * dy, m[2] * dx + m[3] * dy}; }

    /** A direction from the start, turned and mirrored like the block. */
    public int mapDir(int d) { return dir(m, d); }

    /** True when the block is mirrored (an odd number of mirrors). */
    public boolean mirrored() { return m[0] * m[3] - m[1] * m[2] < 0; }

    /** True when the block is neither turned nor mirrored. */
    public boolean straight() { return Arrays.equals(m, IDENTITY); }

    /** How many clockwise quarter turns the block has from its start (0..3), not counting a mirror. */
    public int quarterTurns() {
        int[] t = mirrored() ? times(m, FLIP_X) : m;
        int[] q = IDENTITY;
        for (int k = 0; k < 4; k++) { if (Arrays.equals(q, t)) return k; q = times(CLOCKWISE, q); }
        return 0;
    }

    public static GhostBlock of(Collection<FloorFurni> furni) {
        List<GhostPiece> ps = new ArrayList<>();
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (FloorFurni f : furni) {
            ps.add(new GhostPiece(f.id(), f.typeId(), f.x(), f.y(), round(f.z()), Math.floorMod(f.rot(), 8)));
            minX = Math.min(minX, f.x()); maxX = Math.max(maxX, f.x());
            minY = Math.min(minY, f.y()); maxY = Math.max(maxY, f.y());
        }
        if (ps.isEmpty()) return new GhostBlock(ps, List.of(), 0, 0);
        return new GhostBlock(ps, List.copyOf(ps), Math.floorDiv(minX + maxX, 2), Math.floorDiv(minY + maxY, 2));
    }

    public List<GhostPiece> pieces() { return pieces; }

    /** The block where it began (the originals' spots). */
    public GhostBlock startBlock() { return new GhostBlock(start, start, px, py, IDENTITY); }

    public boolean isEmpty() { return pieces.isEmpty(); }

    public boolean atStart() { return pieces.equals(start); }

    public Optional<GhostPiece> byGhostId(int ghostId) {
        for (GhostPiece p : pieces) if (p.ghostId() == ghostId) return Optional.of(p);
        return Optional.empty();
    }

    public Optional<GhostPiece> byRealId(int realId) {
        for (GhostPiece p : pieces) if (p.realId() == realId) return Optional.of(p);
        return Optional.empty();
    }

    public GhostBlock translate(int dx, int dy, double dz) {
        List<GhostPiece> out = new ArrayList<>();
        for (GhostPiece p : pieces) out.add(p.moved(p.x() + dx, p.y() + dy, p.z() + dz, p.dir()));
        return new GhostBlock(out, start, px + dx, py + dy, m);
    }

    public GhostBlock raise(int hundredths) {
        List<GhostPiece> out = new ArrayList<>();
        for (GhostPiece p : pieces) out.add(p.moved(p.x(), p.y(), (Math.round(p.z() * 100) + hundredths) / 100.0, p.dir()));
        return new GhostBlock(out, start, px, py, m);
    }

    /** Quarter turn of the whole block; each piece's tiles turn about the pivot and its direction moves by 2. */
    public GhostBlock rotate(boolean clockwise, FurniSizes sizes) {
        return rotate(clockwise, sizes, FurniTurns.any());
    }

    /**
     * Quarter turn of the whole block. Each piece turns as if it could face any way (its start direction plus the
     * block's turns, so the tiles always turn exactly), then takes the nearest direction the furni really has.
     */
    public GhostBlock rotate(boolean clockwise, FurniSizes sizes, FurniTurns turns) {
        return transform(clockwise ? CLOCKWISE : COUNTER, sizes, turns);
    }

    /** Mirror of the whole block: left↔right ({@code leftRight}) or front↔back, about the block's middle. */
    public GhostBlock mirror(boolean leftRight, FurniSizes sizes, FurniTurns turns) {
        return transform(leftRight ? FLIP_X : FLIP_Y, sizes, turns);
    }

    /**
     * Applies {@code r} about the pivot. Each piece's tiles move exactly as if it could face any way (its start
     * direction under the block's orientation), then it takes the nearest direction the furni really has.
     */
    private GhostBlock transform(int[] r, FurniSizes sizes, FurniTurns turns) {
        int[] next = times(r, m);
        Map<Integer, GhostPiece> first = new HashMap<>();
        for (GhostPiece s : start) first.put(s.realId(), s);
        List<GhostPiece> out = new ArrayList<>();
        for (GhostPiece p : pieces) {
            GhostPiece s = first.get(p.realId());
            int was = s == null ? p.dir() : dir(m, s.dir()), want = s == null ? dir(r, p.dir()) : dir(next, s.dir());
            int nx = Integer.MAX_VALUE, ny = Integer.MAX_VALUE;
            for (int[] t : Footprint.of(p.x(), p.y(), was, sizes.dims(p.typeId())).tiles()) {
                int rx = t[0] - px, ry = t[1] - py;
                nx = Math.min(nx, px + r[0] * rx + r[1] * ry);
                ny = Math.min(ny, py + r[2] * rx + r[3] * ry);
            }
            out.add(p.moved(nx, ny, p.z(), turns.turn(p.typeId(), want)));
        }
        return new GhostBlock(out, start, px, py, next);
    }

    /**
     * The client asked to move or turn one ghost (Alt+drag or "Girar" in game): a new spot moves the whole block by
     * that piece's step; a new direction turns the whole block clockwise.
     */
    public GhostBlock fromClientMove(int ghostId, int x, int y, int dir, FloorLevels levels, boolean followFloor,
                                     FurniSizes sizes) {
        return fromClientMove(ghostId, x, y, dir, levels, followFloor, sizes, FurniTurns.any());
    }

    public GhostBlock fromClientMove(int ghostId, int x, int y, int dir, FloorLevels levels, boolean followFloor,
                                     FurniSizes sizes, FurniTurns turns) {
        Optional<GhostPiece> hit = byGhostId(ghostId);
        if (hit.isEmpty()) return this;
        GhostPiece p = hit.get();
        if (Math.floorMod(dir, 8) != p.dir()) return rotate(true, sizes, turns);
        double dz = followFloor ? floorDelta(levels, p.x(), p.y(), x, y) : 0;
        return translate(x - p.x(), y - p.y(), dz);
    }

    /** Difference of floor level between two tiles; tiles without floor count as level 0. */
    public static double floorDelta(FloorLevels levels, int ox, int oy, int nx, int ny) {
        return Math.max(0, levels.level(nx, ny)) - Math.max(0, levels.level(ox, oy));
    }

    static double round(double z) { return Math.round(z * 100) / 100.0; }
}
