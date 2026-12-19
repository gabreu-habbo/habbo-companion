package gbuild.selection;

import gearth.protocol.HPacket;

import java.util.Collection;
import java.util.function.Consumer;

/**
 * Mirrors the selection into the game as a white "cartoon" outline: the client-only wired highlight type 0 at full
 * strength (the user rejected neon/glow as too bright and the grey looks as not exact).
 */
public class SelectionHighlighter {

    public static final int TYPE = 0, STRENGTH = 100, COLOR = 0xFFFFFF;

    private final Selection selection;
    private final Consumer<HPacket> toClient;
    private volatile boolean enabled = false;
    private volatile boolean wallOutline = true;

    public SelectionHighlighter(Selection selection, Consumer<HPacket> toClient) {
        this.selection = selection;
        this.toClient = toClient;
        selection.addListener(this::onDiff);
    }

    public synchronized void setEnabled(boolean on) {
        if (on == enabled) return;
        enabled = on;
        if (!selection.isEmpty()) send(selection.floorIds(), selection.wallIds(), on);
    }

    public boolean isEnabled() { return enabled; }

    /** Parede: the white line around chosen wall furni can be switched off (floor furni keep theirs). */
    public synchronized void setWallOutline(boolean on) {
        if (on == wallOutline) return;
        wallOutline = on;
        if (enabled && !selection.wallIds().isEmpty()) toClient.accept(HighlightPackets.highlight(
                java.util.List.of(), selection.wallIds(), TYPE, on ? STRENGTH : 0, COLOR));
    }

    public boolean wallOutline() { return wallOutline; }

    /** Paints the whole selection again (the game drops the outline when it redraws a moved furni). */
    public synchronized void refresh() {
        if (enabled && !selection.isEmpty()) send(selection.floorIds(), selection.wallIds(), true);
    }

    private void send(Collection<Integer> f, Collection<Integer> w, boolean on) {
        if (!wallOutline && on) w = java.util.List.of();
        if (f.isEmpty() && w.isEmpty()) return;
        toClient.accept(HighlightPackets.highlight(f, w, TYPE, on ? STRENGTH : 0, COLOR));
    }

    private synchronized void onDiff(Selection.SelectionDiff d) {
        if (!enabled) return;
        if (!d.removedFloor().isEmpty() || !d.removedWall().isEmpty()) send(d.removedFloor(), d.removedWall(), false);
        if (!d.addedFloor().isEmpty() || !d.addedWall().isEmpty()) send(d.addedFloor(), d.addedWall(), true);
    }
}
