package gbuild.presets;

/**
 * Waits for one clicked floor square (a corner, or where a preset goes). The walk request (MoveAvatar) carries the
 * exact square and wins. A click on a furni only gives a guess (the furni's own square): {@link #hint} keeps it and
 * {@link #settle} uses it a moment later, unless a walk arrived first (walkable furni send both).
 */
public final class TilePick {

    public interface OnTile { void tile(int x, int y); }

    private OnTile waiting;
    private int[] guess;
    private long round;

    public synchronized void await(OnTile then) { waiting = then; guess = null; round++; }

    public synchronized void cancel() { waiting = null; guess = null; round++; }

    public synchronized boolean waiting() { return waiting != null; }

    /** The exact square: answers the wait now. */
    public boolean offer(int x, int y) {
        OnTile t;
        synchronized (this) {
            t = waiting;
            if (t == null) return false;
            waiting = null; guess = null; round++;
        }
        t.tile(x, y);
        return true;
    }

    /** A furni was clicked on square (x, y): remembered as a guess. Returns the round to settle, or −1 if nobody waits. */
    public synchronized long hint(int x, int y) {
        if (waiting == null) return -1;
        guess = new int[]{x, y};
        return round;
    }

    /** Uses the guess of {@code r} if nothing better came since. */
    public boolean settle(long r) {
        OnTile t;
        int[] g;
        synchronized (this) {
            if (r != round || waiting == null || guess == null) return false;
            t = waiting; g = guess;
            waiting = null; guess = null; round++;
        }
        t.tile(g[0], g[1]);
        return true;
    }
}
