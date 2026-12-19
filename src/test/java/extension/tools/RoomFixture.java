package extension.tools;

import furnidata.FurniDataTools;
import game.FloorState;
import gearth.extensions.parsers.HFloorItem;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Builds a room the G-Presets engine can read: floor plan, heightmap, furni, furnidata. */
public final class RoomFixture {

    private RoomFixture() {}

    /** Furnidata with these floor classes (type id = index + 1), then every stack tile class not given. */
    public static FurniDataTools furnidata(String... given) {
        List<String> all = new ArrayList<>(List.of(given));
        for (extension.tools.StackTileSetting t : extension.tools.StackTileSetting.values())
            if (!all.contains(t.getClassName())) all.add(t.getClassName());
        String[] classes = all.toArray(new String[0]);
        JSONArray floor = new JSONArray();
        for (int i = 0; i < classes.length; i++)
            floor.put(new JSONObject().put("id", i + 1).put("classname", classes[i]).put("xdim", 1).put("ydim", 1)
                    .put("bcofferid", -1).put("canstandon", false).put("canlayon", false).put("cansiton", false)
                    .put("defaultdir", 0).put("specialtype", 1).put("revision", 1).put("offerid", -1).put("rentofferid", -1)
                    .put("bc", false).put("rare", false).put("buyout", false).put("rentbuyout", false).put("excludeddynamic", false));
        JSONObject root = new JSONObject()
                .put("roomitemtypes", new JSONObject().put("furnitype", floor))
                .put("wallitemtypes", new JSONObject().put("furnitype", new JSONArray()));
        return FurniDataTools.fromJson(root);
    }

    public static HFloorItem item(int id, int typeId, int x, int y, double z, int dir) {
        HPacket single = new HPacket(0);
        single.appendInt(id); single.appendInt(typeId); single.appendInt(x); single.appendInt(y); single.appendInt(dir);
        single.appendString(Double.toString(z)); single.appendString("0.5");
        single.appendInt(0); single.appendInt(0); single.appendString("0");
        single.appendInt(-1); single.appendInt(1); single.appendInt(7);
        HFloorItem f = new HFloorItem(single);
        f.setOwnerName("dono");
        return f;
    }

    /** A flat w x h room with room id 99 and these furni, loaded into the host's FloorState. */
    public static FloorState load(FakePresetHost h, int w, int hgt, HFloorItem... furni) {
        FloorState floor = new FloorState(h.ext, h.logger, () -> {}, () -> {});
        h.floor = floor;
        StringBuilder plan = new StringBuilder();
        for (int y = 0; y < hgt; y++) { plan.append("0".repeat(w)); if (y < hgt - 1) plan.append('\r'); }
        HPacket fp = new HPacket(0); fp.appendBoolean(false); fp.appendInt(1); fp.appendString(plan.toString());
        h.feed(HMessage.Direction.TOCLIENT, "FloorHeightMap", fp);
        HPacket hm = new HPacket(0); hm.appendInt(w); hm.appendInt(w * hgt);
        for (int i = 0; i < w * hgt; i++) hm.appendUShort(0);
        h.feed(HMessage.Direction.TOCLIENT, "HeightMap", hm);
        HPacket entry = new HPacket(0); entry.appendInt(99); entry.appendBoolean(true);
        h.feed(HMessage.Direction.TOCLIENT, "RoomEntryInfo", entry);
        h.feed(HMessage.Direction.TOCLIENT, "Objects", HFloorItem.constructPacket(furni, 0));
        return floor;
    }

    public static List<String> names(List<HPacket> packets) {
        List<String> out = new ArrayList<>();
        for (HPacket p : packets) out.add(p.packetIncompleteIdentifier());
        return out;
    }

    /** Loads the host's inventory with floor items: pairs of {itemId, typeId}. */
    public static game.Inventory inventory(FakePresetHost h, int[]... items) {
        game.Inventory inv = new game.Inventory(h.ext, h.logger, () -> {});
        h.inventory = inv;
        HPacket p = new HPacket(0);
        p.appendInt(1); p.appendInt(0); p.appendInt(items.length);
        for (int[] it : items) {
            p.appendInt(it[0]); p.appendString("S"); p.appendInt(it[0]); p.appendInt(it[1]); p.appendInt(1);
            p.appendInt(0); p.appendString("");
            p.appendBoolean(true); p.appendBoolean(true); p.appendBoolean(true); p.appendBoolean(true);
            p.appendInt(-1); p.appendBoolean(false); p.appendInt(-1);
            p.appendString(""); p.appendInt(0);
        }
        h.feed(HMessage.Direction.TOCLIENT, "FurniList", p);
        return inv;
    }

    /** Room rights: controller and wired rights. */
    public static game.RoomPermissions rights(FakePresetHost h) {
        game.RoomPermissions r = new game.RoomPermissions(h.ext, h.logger, () -> {});
        h.permissions = r;
        h.feed(HMessage.Direction.TOCLIENT, "YouAreController", new HPacket(0));
        HPacket w = new HPacket(0); w.appendBoolean(true);
        h.feed(HMessage.Direction.TOCLIENT, "WiredPermissions", w);
        return r;
    }
}
