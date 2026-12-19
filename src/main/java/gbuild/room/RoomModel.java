package gbuild.room;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/** Everything G-Build knows about the current room. Thread-safe; listeners fire after every change. */
public class RoomModel {

    private final Map<Integer, FloorFurni> floor = new LinkedHashMap<>();
    private final Map<Integer, WallFurni> wall = new LinkedHashMap<>();
    private final Map<Integer, Double> sizeZ = new HashMap<>();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private char[][] plan = null;          // [x][y]
    private int[][] stack = null;          // [x][y], raw ushorts from HeightMap
    private boolean wholeFloorNext = true, wholeWallNext = true; // the next furni lists are the whole room

    public void addListener(Runnable l) { listeners.add(l); }

    private void changed() { for (Runnable l : listeners) l.run(); }

    public void reset() {
        synchronized (this) {
            floor.clear(); wall.clear(); sizeZ.clear(); plan = null; stack = null; door = null;
            wholeFloorNext = true; wholeWallNext = true;
        }
        changed();
    }

    public synchronized boolean inRoom() { return plan != null; }

    // ---- floor plan / heights ----

    private volatile String floorCode = "";
    private volatile int wallHeight = -1, wallThickness = 0, floorThickness = 0;
    private volatile int[] door = null;
    private volatile java.util.concurrent.CompletableFuture<int[]> doorWait = new java.util.concurrent.CompletableFuture<>();

    /** Wall height from the floor map (-1 = automatic) and wall/floor thickness (-2..1), as the floor editor saves them. */
    public int wallHeight() { return wallHeight; }
    public int wallThickness() { return wallThickness; }
    public int floorThickness() { return floorThickness; }
    public void setWallHeight(int h) { wallHeight = h; }
    public void setThickness(int wall, int floor) { wallThickness = wall; floorThickness = floor; }

    /** The door {x, y, direction}, known after the game answers GetRoomEntryTile; null before. */
    public int[] door() { return door; }

    public synchronized void setDoor(int x, int y, int dir) {
        door = new int[]{x, y, dir};
        doorWait.complete(door);
    }

    /** Completes with the door the next time the game says where it is. */
    public synchronized java.util.concurrent.CompletableFuture<int[]> nextDoor() {
        if (doorWait.isDone()) doorWait = new java.util.concurrent.CompletableFuture<>();
        return doorWait;
    }

    /** The map as Habbo's floor editor takes it: one line per row ("x" = no floor, 0-9/a-z = level). "" outside a room. */
    public String floorCode() { return inRoom() ? floorCode : ""; }

    public void setFloorPlan(String raw) {
        String[] rows = Arrays.stream(raw.split("\r")).filter(r -> !r.isEmpty()).toArray(String[]::new);
        floorCode = String.join("\n", rows);
        int w = rows.length == 0 ? 0 : rows[0].length();
        char[][] p = new char[w][rows.length];
        for (int y = 0; y < rows.length; y++)
            for (int x = 0; x < w; x++)
                p[x][y] = x < rows[y].length() ? rows[y].charAt(x) : 'x';
        synchronized (this) { plan = p; wholeFloorNext = true; wholeWallNext = true; }
        changed();
    }

    public void setStackHeights(int cols, int[] values) {
        int rows = values.length / cols;
        int[][] s = new int[cols][rows];
        for (int y = 0; y < rows; y++)
            for (int x = 0; x < cols; x++)
                s[x][y] = values[y * cols + x];
        synchronized (this) { stack = s; }
        changed();
    }

    public void updateStackHeight(int x, int y, int value) {
        synchronized (this) {
            if (stack == null || x < 0 || y < 0 || x >= stack.length || y >= stack[0].length) return;
            stack[x][y] = value;
        }
        changed();
    }

    public synchronized int width() { return plan == null ? 0 : plan.length; }
    public synchronized int height() { return plan == null || plan.length == 0 ? 0 : plan[0].length; }

    public synchronized char floorChar(int x, int y) {
        if (plan == null || x < 0 || y < 0 || x >= plan.length || y >= plan[0].length) return 'x';
        return plan[x][y];
    }

    /** Floor level of a tile from the floor plan (0-9, a-z = 10..35), or -1 for holes. */
    public synchronized int floorLevel(int x, int y) {
        char c = floorChar(x, y);
        if (c == 'x' || c == 'X') return -1;
        return Character.isDigit(c) ? c - '0' : Character.toLowerCase(c) - 'a' + 10;
    }

    /** Height of the top of the stack on a tile (where the next furni would land). */
    public synchronized double tileTop(int x, int y) {
        if (stack == null || x < 0 || y < 0 || x >= stack.length || y >= stack[0].length) return 0;
        return (stack[x][y] & 16383) / 256.0;
    }

    // ---- floor items ----

    public void putFloor(FloorFurni f) {
        synchronized (this) { floor.put(f.id(), f); }
        changed();
    }

    /**
     * A list of floor furni from the game. The first one after the room (re)loads is the whole room and replaces what
     * was known; later ones (an area hider or a wired showing furni again) only add or update. True when it replaced.
     */
    public boolean receiveFloor(Collection<FloorFurni> all) {
        boolean whole;
        synchronized (this) { whole = wholeFloorNext; wholeFloorNext = false; }
        if (whole) { putAllFloor(all); return true; }
        synchronized (this) { for (FloorFurni f : all) floor.put(f.id(), f); }
        changed();
        return false;
    }

    /** As {@link #receiveFloor}, for wall items. */
    public boolean receiveWall(Collection<WallFurni> all) {
        boolean whole;
        synchronized (this) { whole = wholeWallNext; wholeWallNext = false; }
        if (whole) { putAllWall(all); return true; }
        synchronized (this) { for (WallFurni w : all) wall.put(w.id(), w); }
        changed();
        return false;
    }

    public void putAllFloor(Collection<FloorFurni> all) {
        synchronized (this) { floor.clear(); for (FloorFurni f : all) floor.put(f.id(), f); }
        changed();
    }

    public void removeFloor(int id) {
        boolean had;
        synchronized (this) { had = floor.remove(id) != null; sizeZ.remove(id); }
        if (had) changed();
    }

    /** Own height of a floor furni (its "sizeZ"), 0 when unknown. */
    public synchronized double sizeZ(int id) { return sizeZ.getOrDefault(id, 0.0); }

    public synchronized void putSizeZ(int id, double h) { sizeZ.put(id, h); }

    public void moveFloor(int id, int x, int y, double z) {
        synchronized (this) {
            FloorFurni f = floor.get(id);
            if (f == null) return;
            floor.put(id, f.at(x, y, z));
        }
        changed();
    }

    public synchronized Optional<FloorFurni> floor(int id) { return Optional.ofNullable(floor.get(id)); }
    public synchronized List<FloorFurni> floor() { return List.copyOf(floor.values()); }

    public synchronized List<FloorFurni> at(int x, int y) {
        List<FloorFurni> out = new ArrayList<>();
        for (FloorFurni f : floor.values()) if (f.x() == x && f.y() == y) out.add(f);
        out.sort(Comparator.comparingDouble(FloorFurni::z));
        return out;
    }

    // ---- wall items ----

    public void putWall(WallFurni w) {
        synchronized (this) { wall.put(w.id(), w); }
        changed();
    }

    public void putAllWall(Collection<WallFurni> all) {
        synchronized (this) { wall.clear(); for (WallFurni w : all) wall.put(w.id(), w); }
        changed();
    }

    public void removeWall(int id) {
        boolean had;
        synchronized (this) { had = wall.remove(id) != null; }
        if (had) changed();
    }

    public synchronized Optional<WallFurni> wall(int id) { return Optional.ofNullable(wall.get(id)); }
    public synchronized List<WallFurni> wall() { return List.copyOf(wall.values()); }
}
