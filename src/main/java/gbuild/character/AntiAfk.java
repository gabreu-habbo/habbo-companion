package gbuild.character;

/**
 * Personagem › Extras › "Não ficar ausente": while on, if the player did nothing for the chosen minutes, it is time
 * for one invisible gesture (the game then does not mark them away). Anything the player does pushes it back; leaving
 * the room turns it off. Only decides; the caller sends.
 */
public final class AntiAfk {

    private static final int[] CHOICES = {2, 4, 8};

    private boolean on;
    private int minutes = 4;
    private long last;

    public synchronized void setOn(boolean on, long now) {
        this.on = on;
        last = now;
    }

    public synchronized boolean isOn() { return on; }

    public synchronized int minutes() { return minutes; }

    public synchronized void setMinutes(int m) {
        for (int c : CHOICES) if (c == m) { minutes = m; return; }
        minutes = 4;
    }

    /** 2 → 4 → 8 → 2 minutes. */
    public synchronized void nextInterval() {
        for (int i = 0; i < CHOICES.length; i++)
            if (CHOICES[i] == minutes) { minutes = CHOICES[(i + 1) % CHOICES.length]; return; }
        minutes = 4;
    }

    /** The player walked, talked, danced…: counts as being there. */
    public synchronized void activity(long now) { last = Math.max(last, now); }

    /** True once per quiet interval: send the gesture now. */
    public synchronized boolean due(long now) {
        if (!on || now - last < minutes * 60_000L) return false;
        last = now;
        return true;
    }

    /** Left the room: off. True when it was on (to tell the player). */
    public synchronized boolean roomLeft() {
        boolean was = on;
        on = false;
        return was;
    }
}
