package gbuild.character;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/** Who I am, and who is in the room with me (from the game's own packets; nothing is asked to the server). */
public final class People {

    public record Person(int index, int id, String name, String figure, String gender, String motto) { }

    private int myId = -1;
    private String myName = "", myFigure = "", myGender = "M", myMotto = "";
    private final Map<Integer, Person> room = new LinkedHashMap<>();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    public void addListener(Runnable r) { listeners.add(r); }

    private void changed() { listeners.forEach(Runnable::run); }

    public void me(int id, String name, String figure, String gender, String motto) {
        synchronized (this) {
            myId = id; myName = name; myFigure = figure; myGender = Look.gender(gender); myMotto = motto == null ? "" : motto;
        }
        changed();
    }

    public void myFigure(String figure, String gender) {
        synchronized (this) { myFigure = figure; myGender = Look.gender(gender); }
        changed();
    }

    public void entered(List<Person> list) {
        synchronized (this) {
            for (Person p : list) {
                room.put(p.index(), p);
                if (p.id() == myId) { myFigure = p.figure(); myGender = Look.gender(p.gender()); myMotto = p.motto(); }
            }
        }
        changed();
    }

    public void changed(int index, String figure, String gender, String motto) {
        synchronized (this) {
            Person p = room.get(index);
            if (p == null) return;
            room.put(index, new Person(index, p.id(), p.name(), figure, Look.gender(gender), motto));
            if (p.id() == myId) { myFigure = figure; myGender = Look.gender(gender); myMotto = motto; }
        }
        changed();
    }

    public void left(int index) {
        synchronized (this) { room.remove(index); }
        changed();
    }

    public void roomChanged() {
        synchronized (this) { room.clear(); }
        changed();
    }

    public synchronized int myIndex() {
        for (Person p : room.values()) if (p.id() == myId) return p.index();
        return -1;
    }

    public synchronized String myName() { return myName; }

    public synchronized String myMotto() { return myMotto; }

    public synchronized Look myLook() { return new Look("", myGender, myFigure); }

    public synchronized boolean known() { return myId >= 0 && Look.validFigure(myFigure); }

    public synchronized List<Person> others() {
        List<Person> l = new ArrayList<>();
        for (Person p : room.values()) if (p.id() != myId) l.add(p);
        return l;
    }
}
