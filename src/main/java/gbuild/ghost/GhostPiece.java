package gbuild.ghost;

import gbuild.selection.GhostPackets;

/** One furni of the ghost block: where its real furni would go. z is kept rounded to 0.01. */
public record GhostPiece(int realId, int typeId, int x, int y, double z, int dir) {

    public int ghostId() { return GhostPackets.ghostId(realId); }

    GhostPiece moved(int nx, int ny, double nz, int ndir) {
        return new GhostPiece(realId, typeId, nx, ny, GhostBlock.round(nz), Math.floorMod(ndir, 8));
    }
}
