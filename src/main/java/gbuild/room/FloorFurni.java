package gbuild.room;

/** A floor item as G-Build sees it. rot is Habbo's 0..7 direction. */
public record FloorFurni(int id, int typeId, int x, int y, double z, int rot) {
    public FloorFurni at(int nx, int ny, double nz) { return new FloorFurni(id, typeId, nx, ny, nz, rot); }
    public FloorFurni withRot(int r) { return new FloorFurni(id, typeId, x, y, z, ((r % 8) + 8) % 8); }
}
