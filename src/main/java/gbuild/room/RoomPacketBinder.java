package gbuild.room;

import gearth.extensions.ExtensionBase;
import gearth.extensions.parsers.HFloorItem;
import gearth.extensions.parsers.HWallItem;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Keeps a RoomModel in sync with the room packets Habbo sends to the client. Read-only: never blocks. */
public final class RoomPacketBinder {

    private RoomPacketBinder() {}

    public static void bind(ExtensionBase ext, RoomModel m, Consumer<String> log) {
        bind(ext, m, new FloorItemCache(), log);
    }

    public static void bind(ExtensionBase ext, RoomModel m, FloorItemCache cache, Consumer<String> log) {
        unread = log;
        in(ext, "RoomReady", p -> { m.reset(); cache.clear(); });
        in(ext, "CloseConnection", p -> m.reset());
        ext.intercept(HMessage.Direction.TOSERVER, "Quit", msg -> m.reset());

        in(ext, "FloorHeightMap", p -> { readFloorPlan(p, m); log.accept("planta do quarto lida"); });
        in(ext, "HeightMap", p -> readHeightMap(p, m));
        in(ext, "RoomVisualizationSettings", p -> { p.readBoolean(); m.setThickness(p.readInteger(), p.readInteger()); });
        in(ext, "RoomEntryTile", p -> m.setDoor(p.readInteger(), p.readInteger(), p.readInteger()));
        in(ext, "HeightMapUpdate", p -> readHeightMapUpdate(p, m));

        in(ext, "Objects", p -> {
            List<FloorFurni> all = new ArrayList<>();
            HFloorItem[] items = HFloorItem.parse(p);
            for (HFloorItem f : items) all.add(toFloor(f));
            // only the list right after the room loads is the whole room; later ones bring back a few furni
            boolean whole = m.receiveFloor(all);
            if (whole) cache.clear();
            for (HFloorItem f : items) { cache.put(f); m.putSizeZ(f.getId(), sizeZ(f)); }
            if (whole) log.accept(all.size() + " mobis de chão");
        });
        in(ext, "ObjectAdd", p -> {
            HFloorItem f = new HFloorItem(p);
            f.setOwnerName(p.readString());
            record(f, m, cache);
        });
        in(ext, "ObjectUpdate", p -> {
            HFloorItem f = new HFloorItem(p);
            cache.get(f.getId()).ifPresent(old -> f.setOwnerName(old.getOwnerName()));
            record(f, m, cache);
        });
        in(ext, "ObjectRemove", p -> { int id = parseId(p.readString()); cache.remove(id); m.removeFloor(id); });
        in(ext, "SlideObjectBundle", p -> readSlide(p, m));
        in(ext, "WiredFurniMove", p -> {
            p.readInteger(); p.readInteger();
            int nx = p.readInteger(), ny = p.readInteger();
            p.readString();
            double nz = Double.parseDouble(p.readString());
            m.moveFloor(p.readInteger(), nx, ny, nz);
        });

        in(ext, "Items", p -> {
            List<WallFurni> all = new ArrayList<>();
            for (HWallItem w : HWallItem.parse(p)) {
                WallFurni wf = toWall(w);
                if (wf != null) all.add(wf);
                else unparsedWall(w);
            }
            if (m.receiveWall(all)) log.accept(all.size() + " mobis de parede");
        });
        in(ext, "ItemAdd", p -> { HWallItem h = new HWallItem(p); WallFurni w = toWall(h); if (w != null) m.putWall(w); else unparsedWall(h); });
        in(ext, "ItemUpdate", p -> { HWallItem h = new HWallItem(p); WallFurni w = toWall(h); if (w != null) m.putWall(w); else unparsedWall(h); });
        in(ext, "ItemRemove", p -> m.removeWall(parseId(p.readString())));
    }

    private static volatile Consumer<String> unread = s -> {};
    private static final java.util.Set<String> warned = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static void in(ExtensionBase ext, String name, Consumer<HPacket> handler) {
        ext.intercept(HMessage.Direction.TOCLIENT, name, msg -> {
            HPacket p = msg.getPacket();
            try {
                handler.accept(p);
            } catch (RuntimeException e) {
                // a packet layout we do not understand must never break the game; say it once so a missing furni has a reason
                if (warned.add(name)) unread.accept("Não consegui ler " + name + " (" + e + "): alguns mobis podem faltar no G-Build.");
            } finally {
                p.resetReadIndex();
            }
        });
    }

    /** Stores a floor item everywhere G-Build keeps one: the model, its height and the full-item cache. */
    static void record(HFloorItem f, RoomModel m, FloorItemCache cache) {
        cache.put(f);
        m.putFloor(toFloor(f));
        m.putSizeZ(f.getId(), sizeZ(f));
    }

    /** HFloorItem keeps sizeZ but has no getter: it is the 7th field it writes (id, type, x, y, dir, z, sizeZ). */
    static double sizeZ(HFloorItem f) {
        HPacket tmp = new HPacket(0);
        f.appendToPacket(tmp);
        for (int i = 0; i < 5; i++) tmp.readInteger();
        tmp.readString();
        try { return Double.parseDouble(tmp.readString()); } catch (NumberFormatException e) { return 0; }
    }

    static FloorFurni toFloor(HFloorItem f) {
        return new FloorFurni(f.getId(), f.getTypeId(), f.getTile().getX(), f.getTile().getY(),
                f.getTile().getZ(), f.getFacing().ordinal());
    }

    /** A wall item whose position the app cannot read is left out: say so once, with the text the game sent. */
    private static void unparsedWall(HWallItem w) {
        if (warned.add("wall:" + w.getLocation()))
            unread.accept("Mobi de parede " + w.getId() + " ficou de fora: posição desconhecida \"" + w.getLocation() + "\".");
    }

    static WallFurni toWall(HWallItem w) {
        WallLocation loc = WallLocation.tryParse(w.getLocation());
        return loc == null ? null : new WallFurni(w.getId(), w.getTypeId(), loc);
    }

    static int parseId(String s) {
        return Integer.parseInt(s.trim());
    }

    static void readFloorPlan(HPacket p, RoomModel m) {
        p.readBoolean();
        m.setWallHeight(p.readInteger());
        m.setFloorPlan(p.readString());
    }

    static void readHeightMap(HPacket p, RoomModel m) {
        int cols = p.readInteger(), tiles = p.readInteger();
        int[] v = new int[tiles];
        for (int i = 0; i < tiles; i++) v[i] = p.readUshort();
        m.setStackHeights(cols, v);
    }

    static void readHeightMapUpdate(HPacket p, RoomModel m) {
        int n = p.readByte();
        for (int i = 0; i < n; i++) {
            int x = p.readByte() & 0xFF, y = p.readByte() & 0xFF;
            m.updateStackHeight(x, y, p.readUshort());
        }
    }

    static void readSlide(HPacket p, RoomModel m) {
        p.readInteger(); p.readInteger();
        int nx = p.readInteger(), ny = p.readInteger();
        int n = p.readInteger();
        for (int i = 0; i < n; i++) {
            int id = p.readInteger();
            p.readString();
            double nz = Double.parseDouble(p.readString());
            m.moveFloor(id, nx, ny, nz);
        }
    }
}
