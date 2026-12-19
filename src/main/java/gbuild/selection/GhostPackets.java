package gbuild.selection;

import gearth.extensions.parsers.HDirection;
import gearth.extensions.parsers.HFloorItem;
import gearth.extensions.parsers.HPoint;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;

/**
 * Client-only copies ("ghosts") of floor furni. The server never hears of them: every packet the client sends
 * about a ghost id is blocked by G-Build.
 */
public final class GhostPackets {

    private GhostPackets() {}

    public static int ghostId(int realId) {
        return 2_000_000_001 + Math.floorMod(realId, 140_000_000);
    }

    /** ObjectAdd: a copy of {@code source} with the ghost id at the given spot, + owner name "" (Volt FurnitureFloorAddParser). */
    public static HPacket add(HFloorItem source, int ghostId, int x, int y, double z, int dir) {
        HPacket p = new HPacket("ObjectAdd", HMessage.Direction.TOCLIENT);
        copy(source, ghostId, x, y, z, dir).appendToPacket(p);
        p.appendString("");
        return p;
    }

    /** ObjectUpdate: same furni layout as ObjectAdd, without the owner name. */
    public static HPacket update(HFloorItem source, int ghostId, int x, int y, double z, int dir) {
        HPacket p = new HPacket("ObjectUpdate", HMessage.Direction.TOCLIENT);
        copy(source, ghostId, x, y, z, dir).appendToPacket(p);
        return p;
    }

    /** SlideObjectBundle for one furni (the roller/wired glide): oldX, oldY, newX, newY, [id, oldZ, newZ], roller 0, no avatar. */
    public static HPacket slide(int id, int oldX, int oldY, double oldZ, int newX, int newY, double newZ) {
        HPacket p = new HPacket("SlideObjectBundle", HMessage.Direction.TOCLIENT);
        p.appendInt(oldX); p.appendInt(oldY); p.appendInt(newX); p.appendInt(newY);
        p.appendInt(1);
        p.appendInt(id);
        p.appendString(z(oldZ));
        p.appendString(z(newZ));
        p.appendInt(0);
        p.appendInt(0);
        return p;
    }

    /** Height as the game writes it: rounded to 0.01, shortest form ("0.0", "1.25"). */
    public static String z(double v) {
        return Double.toString(Math.round(v * 100) / 100.0);
    }

    private static HFloorItem copy(HFloorItem source, int id, int x, int y, double z, int dir) {
        HPacket tmp = new HPacket(0);
        source.appendToPacket(tmp);
        HFloorItem c = new HFloorItem(tmp);
        c.setId(id);
        c.setTile(new HPoint(x, y, Math.round(z * 100) / 100.0));
        c.setFacing(HDirection.values()[Math.floorMod(dir, 8)]);
        return c;
    }

    /** ObjectRemove: string id, bool expired, int picker, int delay, bool byInvisibleFurniManager. */
    public static HPacket remove(int ghostId) {
        HPacket p = new HPacket("ObjectRemove", HMessage.Direction.TOCLIENT);
        p.appendString(Integer.toString(ghostId));
        p.appendBoolean(false);
        p.appendInt(0);
        p.appendInt(0);
        p.appendBoolean(false);
        return p;
    }
}
