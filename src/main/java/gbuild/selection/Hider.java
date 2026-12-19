package gbuild.selection;

import gearth.protocol.HPacket;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Ocultar: furni made invisible on this screen only (the game client), clicks going through them. Nothing reaches the
 * server and nothing is picked. They come back with {@link #showAll} or when the room loads again.
 */
public final class Hider {

    private final Consumer<HPacket> toClient;
    private final Set<Integer> floor = new LinkedHashSet<>(), wall = new LinkedHashSet<>();
    private final List<Runnable> listeners = new java.util.concurrent.CopyOnWriteArrayList<>();

    public Hider(Consumer<HPacket> toClient) { this.toClient = toClient; }

    public void addListener(Runnable r) { listeners.add(r); }

    private void changed() { for (Runnable r : listeners) r.run(); }

    public void hide(int id, boolean isWall) {
        synchronized (this) {
            if (!(isWall ? wall : floor).add(id)) return;
        }
        toClient.accept(isWall ? HighlightPackets.transparency(List.of(), List.of(id), 100, true)
                : HighlightPackets.transparency(List.of(id), List.of(), 100, true));
        changed();
    }

    public synchronized int count() { return floor.size() + wall.size(); }

    /** Every hidden furni visible again. */
    public void showAll() {
        List<Integer> f, w;
        synchronized (this) {
            if (floor.isEmpty() && wall.isEmpty()) return;
            f = new ArrayList<>(floor);
            w = new ArrayList<>(wall);
            floor.clear();
            wall.clear();
        }
        toClient.accept(HighlightPackets.transparency(f, w, 0, false));
        changed();
    }

    /** The room loaded again (or was left): the client shows everything anyway. */
    public void forget() {
        synchronized (this) {
            if (floor.isEmpty() && wall.isEmpty()) return;
            floor.clear();
            wall.clear();
        }
        changed();
    }
}
