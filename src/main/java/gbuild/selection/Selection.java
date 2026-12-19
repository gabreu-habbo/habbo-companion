package gbuild.selection;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** The single selection of furni shared by the map, the control pad and in-game picking. Thread-safe. */
public class Selection {

    public record SelectionDiff(Set<Integer> addedFloor, Set<Integer> removedFloor,
                                Set<Integer> addedWall, Set<Integer> removedWall) {
        boolean isEmpty() {
            return addedFloor.isEmpty() && removedFloor.isEmpty() && addedWall.isEmpty() && removedWall.isEmpty();
        }
    }

    private final Set<Integer> floor = new LinkedHashSet<>();
    private final Set<Integer> wall = new LinkedHashSet<>();
    private final List<Consumer<SelectionDiff>> listeners = new CopyOnWriteArrayList<>();
    private long version = 0;

    public void addListener(Consumer<SelectionDiff> l) { listeners.add(l); }

    public synchronized Set<Integer> floorIds() { return Set.copyOf(floor); }
    public synchronized Set<Integer> wallIds() { return Set.copyOf(wall); }
    public synchronized long version() { return version; }
    public synchronized boolean isEmpty() { return floor.isEmpty() && wall.isEmpty(); }

    public void toggleFloor(int id) {
        SelectionDiff d;
        synchronized (this) {
            d = floor.remove(id) ? diff(Set.of(), Set.of(id), Set.of(), Set.of())
                                 : diff(Set.of(id), Set.of(), Set.of(), Set.of());
            if (d.addedFloor().contains(id)) floor.add(id);
        }
        fire(d);
    }

    public void toggleWall(int id) {
        SelectionDiff d;
        synchronized (this) {
            d = wall.remove(id) ? diff(Set.of(), Set.of(), Set.of(), Set.of(id))
                                : diff(Set.of(), Set.of(), Set.of(id), Set.of());
            if (d.addedWall().contains(id)) wall.add(id);
        }
        fire(d);
    }

    public void setFloor(Set<Integer> ids) { set(ids, null); }

    public void set(Set<Integer> floorIds, Set<Integer> wallIds) {
        SelectionDiff d;
        synchronized (this) {
            Set<Integer> addF = new LinkedHashSet<>(floorIds), remF = new LinkedHashSet<>(floor);
            addF.removeAll(floor); remF.removeAll(floorIds);
            Set<Integer> addW = new LinkedHashSet<>(), remW = new LinkedHashSet<>();
            if (wallIds != null) {
                addW.addAll(wallIds); addW.removeAll(wall);
                remW.addAll(wall); remW.removeAll(wallIds);
            }
            floor.removeAll(remF); floor.addAll(addF);
            wall.removeAll(remW); wall.addAll(addW);
            d = diff(addF, remF, addW, remW);
        }
        fire(d);
    }

    public void clear() { set(Set.of(), Set.of()); }

    /** Removes ids that no longer exist in the room (e.g. picked up by someone else). */
    public void retainExisting(Set<Integer> existingFloor, Set<Integer> existingWall) {
        Set<Integer> f, w;
        synchronized (this) {
            f = new LinkedHashSet<>(floor); f.retainAll(existingFloor);
            w = new LinkedHashSet<>(wall); w.retainAll(existingWall);
        }
        set(f, w);
    }

    private SelectionDiff diff(Set<Integer> af, Set<Integer> rf, Set<Integer> aw, Set<Integer> rw) {
        SelectionDiff d = new SelectionDiff(Set.copyOf(af), Set.copyOf(rf), Set.copyOf(aw), Set.copyOf(rw));
        if (!d.isEmpty()) version++;
        return d;
    }

    private void fire(SelectionDiff d) {
        if (d.isEmpty()) return;
        for (Consumer<SelectionDiff> l : listeners) l.accept(d);
    }
}
