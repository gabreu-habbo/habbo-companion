package gbuild.character;

import gearth.extensions.parsers.HEntity;
import gearth.extensions.parsers.HEntityType;
import gearth.protocol.HPacket;

import java.util.ArrayList;
import java.util.List;

/** Reads the game's character packets into {@link People}. A packet that does not read is skipped. */
public final class CharacterPackets {

    private CharacterPackets() { }

    /** UserObject: id, name, figure, gender, motto, ... */
    public static void userObject(HPacket p, People people) {
        try {
            int id = p.readInteger();
            String name = p.readString(), figure = p.readString(), gender = p.readString(), motto = p.readString();
            people.me(id, name, figure, gender, motto);
        } catch (RuntimeException ignored) {
        } finally { p.resetReadIndex(); }
    }

    /** FigureUpdate: my own new look (figure, gender). */
    public static void figureUpdate(HPacket p, People people) {
        try {
            String figure = p.readString(), gender = p.readString();
            people.myFigure(figure, gender);
        } catch (RuntimeException ignored) {
        } finally { p.resetReadIndex(); }
    }

    /** Users: everyone entering the room (G-Earth's own parser; only people, no pets or bots). */
    public static void users(HPacket p, People people) {
        try {
            List<People.Person> list = new ArrayList<>();
            for (HEntity e : HEntity.parse(p)) {
                if (e.getEntityType() != HEntityType.HABBO) continue;
                String g = e.getGender() == null ? "M" : e.getGender().toString();
                list.add(new People.Person(e.getIndex(), e.getId(), e.getName(), e.getFigureId(), g, e.getMotto()));
            }
            people.entered(list);
        } catch (RuntimeException ignored) {
        } finally { p.resetReadIndex(); }
    }

    /** UserChange: someone in the room changed look or motto (index, figure, gender, motto, score). */
    public static void userChange(HPacket p, People people) {
        try {
            int index = p.readInteger();
            String figure = p.readString(), gender = p.readString(), motto = p.readString();
            people.changed(index, figure, gender, motto);
        } catch (RuntimeException ignored) {
        } finally { p.resetReadIndex(); }
    }

    /** UserRemove: someone left (index as text). */
    public static void userRemove(HPacket p, People people) {
        try {
            people.left(Integer.parseInt(p.readString().trim()));
        } catch (RuntimeException ignored) {
        } finally { p.resetReadIndex(); }
    }
}
