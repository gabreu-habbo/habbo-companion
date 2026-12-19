package gbuild.wall;

import gbuild.move.MoveEngine;
import gbuild.move.MovePlanner;
import gbuild.room.RoomModel;
import gbuild.room.WallFurni;
import gbuild.room.WallLocation;

import java.util.*;

/**
 * Build → Parede: the arrows move the selected wall furni at once (no ghost; walls have none), one MoveWallItem each,
 * paced by the MoveEngine. Each arrow is one undo step (up to {@link #MAX}); Desfazer puts them back one step at a time.
 */
public final class WallMover {

    public static final int MAX = 10;
    public static final String SELECT_FIRST = "Selecione mobis de parede primeiro.";
    public static final String NOTHING = "Nada para desfazer.";
    public static final String ALREADY_IN_ROW = "Já estão lado a lado.";
    public static final String TWO_FOR_ROW = "Escolha dois ou mais mobis de parede para juntar.";

    private final RoomModel room;
    private final MoveEngine engine;
    private final Deque<Map<Integer, WallLocation>> history = new ArrayDeque<>();

    public WallMover(RoomModel room, MoveEngine engine) {
        this.room = room;
        this.engine = engine;
    }

    public synchronized int undoCount() { return history.size(); }

    public synchronized void forget() { history.clear(); }

    /**
     * Like Build Tools' poster mover: (dx, dy) moves the square the item hangs from (w=), which also decides whether
     * it is drawn in front of or behind the furni; (dox, doy) moves it in screen pixels (l=) without changing the square.
     */
    public String nudge(Set<Integer> ids, int dx, int dy, int dox, int doy) {
        Map<Integer, WallLocation> before = where(ids), after = new LinkedHashMap<>();
        if (before.isEmpty()) return SELECT_FIRST;
        before.forEach((id, l) -> after.put(id, l.step(dx, dy, dox, doy)));
        return send(before, after);
    }

    /** Hangs them on the left (l) or right (r) wall; items already there are left alone. */
    public String side(Set<Integer> ids, boolean left) {
        Map<Integer, WallLocation> all = where(ids), before = new LinkedHashMap<>(), after = new LinkedHashMap<>();
        if (all.isEmpty()) return SELECT_FIRST;
        all.forEach((id, l) -> { if (l.left() != left) { before.put(id, l); after.put(id, l.withSide(left)); } });
        return before.isEmpty() ? null : send(before, after);
    }

    private Map<Integer, WallLocation> where(Set<Integer> ids) {
        Map<Integer, WallLocation> planned = engine.plannedWall();
        Map<Integer, WallLocation> out = new LinkedHashMap<>();
        for (int id : new TreeSet<>(ids)) {
            WallLocation l = planned.containsKey(id) ? planned.get(id) : room.wall(id).map(WallFurni::loc).orElse(null);
            if (l != null) out.put(id, l);
        }
        return out;
    }

    private String send(Map<Integer, WallLocation> before, Map<Integer, WallLocation> after) {
        List<MovePlanner.PacketStep> steps = new ArrayList<>();
        after.forEach((id, t) -> steps.add(new MovePlanner.PacketStep("MoveWallItem", List.of(id, t.format()))));
        String why = engine.submit(new MovePlanner.Plan(steps, Map.of(), after, null));
        if (why != null) return why;
        synchronized (this) {
            history.addLast(before);
            while (history.size() > MAX) history.removeFirst();
        }
        return null;
    }

    /** Where the first of these wall furni is (or is about to be, while moves are queued); null when none. */
    /** The furni whose position {@link #position} shows (the lowest id); -1 when none. */
    public int shownId(Set<Integer> ids) {
        return where(ids).keySet().stream().findFirst().orElse(-1);
    }

    public WallLocation position(Set<Integer> ids) {
        return where(ids).values().stream().findFirst().orElse(null);
    }

    /** Puts every one of these wall furni on {@code to} (a pasted position); one undo step. */
    public String placeAt(Set<Integer> ids, WallLocation to) {
        Map<Integer, WallLocation> before = where(ids), after = new LinkedHashMap<>();
        if (before.isEmpty()) return SELECT_FIRST;
        before.keySet().forEach(id -> after.put(id, to));
        return send(before, after);
    }

    /**
     * Juntar: side by side along the wall of the leftmost one, {@code gap} pixels apart. {@code edges} gives each
     * picture's left and right edge from its anchor (null when not known: then a 32 px wide picture is assumed).
     */
    public String lineUp(Set<Integer> ids, java.util.function.IntFunction<int[]> edges, int gap) {
        Map<Integer, WallLocation> before = where(ids);
        if (before.isEmpty()) return SELECT_FIRST;
        if (before.size() < 2) return TWO_FOR_ROW;
        List<WallRow.Item> items = new ArrayList<>();
        before.forEach((id, l) -> {
            int[] e = edges.apply(id);
            items.add(new WallRow.Item(id, l, e == null ? 0 : e[0], e == null ? 32 : e[1]));
        });
        Map<Integer, WallLocation> row = WallRow.line(items, gap), from = new LinkedHashMap<>(), to = new LinkedHashMap<>();
        row.forEach((id, l) -> { if (!l.equals(before.get(id))) { from.put(id, before.get(id)); to.put(id, l); } });
        return to.isEmpty() ? ALREADY_IN_ROW : send(from, to);
    }

    public String undo() {
        Map<Integer, WallLocation> before;
        synchronized (this) { before = history.pollLast(); }
        if (before == null) return NOTHING;
        List<MovePlanner.PacketStep> steps = new ArrayList<>();
        before.forEach((id, l) -> steps.add(new MovePlanner.PacketStep("MoveWallItem", List.of(id, l.format()))));
        return engine.submit(new MovePlanner.Plan(steps, Map.of(), before, null));
    }
}
