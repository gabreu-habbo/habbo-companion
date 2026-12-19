package gbuild.room;

public record WallFurni(int id, int typeId, WallLocation loc) {
    public WallFurni at(WallLocation l) { return new WallFurni(id, typeId, l); }
}
