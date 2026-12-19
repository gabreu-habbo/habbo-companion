package gbuild.room;

import gearth.extensions.parsers.HFloorItem;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** The last full floor item the game sent for each id, so G-Build can draw exact client-only copies of it. */
public class FloorItemCache {

    private final Map<Integer, HFloorItem> items = new ConcurrentHashMap<>();

    public void put(HFloorItem f) { items.put(f.getId(), f); }
    public void remove(int id) { items.remove(id); }
    public void clear() { items.clear(); }
    public Optional<HFloorItem> get(int id) { return Optional.ofNullable(items.get(id)); }
}
