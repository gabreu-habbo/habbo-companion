package gbuild.character;

import java.util.function.LongSupplier;

/**
 * One click = one packet, the same packet the game's own buttons send, never faster than once a second.
 * "Provar" changes the look only on this screen (a packet to the game, not to the server).
 */
public final class CharacterActions {

    public interface Sender { boolean send(boolean toServer, String name, Object... args); }

    public enum Result { SENT, TOO_FAST, NOT_IN_ROOM, INVALID, FAILED }

    public static final int MOTTO_MAX = 38;
    static final long GAP_MS = 1000;
    /** Expressions the client has buttons for: wave, kiss, laugh, idle (zzz), thumbs up. */
    static final java.util.Set<Integer> EXPRESSIONS = java.util.Set.of(1, 2, 3, 5, 7);

    private final People people;
    private final Sender out;
    private final LongSupplier clock;
    private long last = Long.MIN_VALUE / 2;
    private boolean tryingOn;

    public CharacterActions(People people, Sender out, LongSupplier clock) {
        this.people = people;
        this.out = out;
        this.clock = clock;
    }

    public Result wear(Look l) {
        if (l == null || !Look.validFigure(l.figure())) return Result.INVALID;
        Result r = server("UpdateFigureData", Look.gender(l.gender()), l.figure());
        if (r == Result.SENT) tryingOn = false;
        return r;
    }

    public Result dance(int style) { return style < 0 || style > 4 ? Result.INVALID : inRoom("Dance", style); }

    public Result sign(int sign) { return sign < 0 || sign > 17 ? Result.INVALID : inRoom("Sign", sign); }

    public Result expression(int e) { return EXPRESSIONS.contains(e) ? inRoom("AvatarExpression", e) : Result.INVALID; }

    public Result sit(boolean sit) { return inRoom("ChangePosture", sit ? 1 : 0); }

    public Result motto(String text) {
        String t = text == null ? "" : text.strip();
        if (t.length() > MOTTO_MAX) t = t.substring(0, MOTTO_MAX);
        return server("ChangeMotto", t);
    }

    /** Shows the look on my avatar on my screen only; nobody else sees it and nothing is saved. */
    public synchronized Result tryOn(Look l) {
        int me = people.myIndex();
        if (me < 0) return Result.NOT_IN_ROOM;
        if (l == null || !Look.validFigure(l.figure())) return Result.INVALID;
        if (!out.send(false, "UserChange", me, l.figure(), Look.gender(l.gender()), people.myMotto(), 0)) return Result.FAILED;
        tryingOn = true;
        return Result.SENT;
    }

    public synchronized Result stopTryingOn() {
        if (!tryingOn) return Result.SENT;
        int me = people.myIndex();
        tryingOn = false;
        if (me < 0) return Result.NOT_IN_ROOM;
        Look real = people.myLook();
        return out.send(false, "UserChange", me, real.figure(), real.gender(), people.myMotto(), 0) ? Result.SENT : Result.FAILED;
    }

    public synchronized boolean tryingOn() { return tryingOn; }

    private Result inRoom(String name, Object... args) {
        return people.myIndex() < 0 ? Result.NOT_IN_ROOM : server(name, args);
    }

    private synchronized Result server(String name, Object... args) {
        long now = clock.getAsLong();
        if (now - last < GAP_MS) return Result.TOO_FAST;
        if (!out.send(true, name, args)) return Result.FAILED;
        last = now;
        return Result.SENT;
    }
}
