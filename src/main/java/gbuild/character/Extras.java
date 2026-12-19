package gbuild.character;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Personagem › Extras: small comforts in the style of Habbo AirPlus. Most only change what this client shows or keep
 * one of the player's own packets from leaving (typing bubble, turning to who was clicked); "Não ficar ausente" sends
 * one invisible gesture after quiet minutes and turns off on a room change. Options are saved; anti-AFK never starts
 * on by itself.
 */
public final class Extras {

    /** Sends a packet by short name; false when it could not go. */
    public interface Sender { boolean send(boolean toServer, String name, Object... args); }

    public enum Option {
        KEEP_DANCE("extraKeepDance"),
        ALERT_ENTRY("extraAlertEntry"),
        HIDE_BUBBLES("extraHideBubbles"),
        NO_TYPING("extraNoTyping"),
        NO_TURN("extraNoTurn"),
        CLICK_THROUGH("extraClickThrough");

        final String key;

        Option(String key) { this.key = key; }
    }

    /** What the player sends that counts as being there (anti-AFK waits again). */
    private static final List<String> ACTIVITY = List.of("MoveAvatar", "Chat", "Shout", "Whisper", "Dance", "Sign",
            "AvatarExpression", "ChangePosture", "LookTo", "StartTyping");
    /** Users packets this soon after entering are the people already there, not newcomers. */
    private static final long SETTLE_MS = 3000;

    private final Sender sender;
    private final BiConsumer<String, Object> save;
    private final java.util.EnumMap<Option, Boolean> on = new java.util.EnumMap<>(Option.class);
    private final AntiAfk afk = new AntiAfk();
    private volatile int lastDance;
    private volatile long roomAt = Long.MIN_VALUE / 2;

    public Extras(Sender sender, Function<String, String> load, BiConsumer<String, Object> save) {
        this.sender = sender;
        this.save = save;
        for (Option o : Option.values()) on.put(o, Boolean.parseBoolean(load.apply(o.key)));
        String m = load.apply("extraAfkMinutes");
        try { afk.setMinutes(m == null ? 4 : Integer.parseInt(m)); } catch (NumberFormatException e) { afk.setMinutes(4); }
    }

    public synchronized boolean on(Option o) { return on.get(o); }

    public void set(Option o, boolean value) {
        synchronized (this) { on.put(o, value); }
        save.accept(o.key, value);
        if (o == Option.CLICK_THROUGH) sender.send(false, "YouArePlayingGame", value);
    }

    // ---- anti-AFK

    public boolean antiAfkOn() { return afk.isOn(); }

    public void setAntiAfk(boolean value, long now) { afk.setOn(value, now); }

    public int minutes() { return afk.minutes(); }

    public void nextInterval() {
        afk.nextInterval();
        save.accept("extraAfkMinutes", afk.minutes());
    }

    /** Call every few seconds: sends the gesture when it is time. */
    public void tick(long now) {
        if (afk.due(now)) sender.send(true, "AvatarExpression", 0);
    }

    // ---- packets

    /** A packet the player sends; true: keep it from leaving. Also counts as activity. */
    public boolean blockOutgoing(String name, long now) {
        if (ACTIVITY.contains(name)) afk.activity(now);
        return switch (name) {
            case "StartTyping", "CancelTyping" -> on(Option.NO_TYPING);
            case "LookTo" -> on(Option.NO_TURN);
            default -> false;
        };
    }

    /** A speech bubble from the person at {@code index}; true: do not show it. Mine always show. */
    public boolean blockChat(int index, int myIndex) {
        return on(Option.HIDE_BUBBLES) && index != myIndex;
    }

    /** The player started (style 1–4) or stopped (0) dancing. */
    public void danced(int style) { lastDance = style; }

    /** The dance to put back after a room change (0: none). */
    public int danceToKeep() { return on(Option.KEEP_DANCE) ? lastDance : 0; }

    /** A new room loaded. Returns a notice when anti-AFK turned off. */
    public String roomEntered(long now) {
        roomAt = now;
        if (on(Option.CLICK_THROUGH)) sender.send(false, "YouArePlayingGame", true);
        return afk.roomLeft() ? "Não ficar ausente desligou: você trocou de quarto." : null;
    }

    /** People appeared in the room; a notice when they are newcomers and the player asked to know. */
    public String entered(List<String> names, long now) {
        if (!on(Option.ALERT_ENTRY) || names.isEmpty() || now - roomAt < SETTLE_MS) return null;
        if (names.size() == 1) return names.get(0) + " entrou no quarto.";
        String all = String.join(", ", names.subList(0, names.size() - 1)) + " e " + names.get(names.size() - 1);
        return all + " entraram no quarto.";
    }
}
