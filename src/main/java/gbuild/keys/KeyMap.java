package gbuild.keys;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Configurações › Entrada: which key does what. Saved as "MAIN=Enter;UNDO=Ctrl+Z;…" (JavaFX key names); anything
 * unreadable keeps the usual key. One key belongs to one action only. The NumPad arrows are fixed and not listed.
 */
public final class KeyMap {

    /** The editable shortcuts, in the order Configurações lists them. */
    public enum Action {
        MAIN("Ação principal", "Enter"),
        UNDO("Desfazer", "Ctrl+Z"),
        UP("Subir", "Add"),
        DOWN("Descer", "Subtract"),
        TURN("Girar", "R"),
        HIDE("Esconder originais", "H"),
        STEP("Mudar distância", null);

        public final String label;
        final String usual;

        Action(String label, String usual) { this.label = label; this.usual = usual; }

        public Key usual() { return usual == null ? null : Key.parse(usual); }
    }

    /** A key with its modifiers; {@code code} is the JavaFX KeyCode name ("Enter", "Z", "Numpad 7", "Add"). */
    public record Key(String code, boolean ctrl, boolean shift, boolean alt) {

        public static Key parse(String s) {
            if (s == null || s.isBlank()) return null;
            boolean c = false, sh = false, a = false;
            String code = null;
            for (String part : s.split("\\+")) {
                String p = part.trim();
                if (p.isEmpty()) continue;
                switch (p.toLowerCase(Locale.ROOT)) {
                    case "ctrl" -> c = true;
                    case "shift" -> sh = true;
                    case "alt" -> a = true;
                    default -> code = p;
                }
            }
            return code == null ? null : new Key(code, c, sh, a);
        }

        public String save() {
            return (ctrl ? "Ctrl+" : "") + (shift ? "Shift+" : "") + (alt ? "Alt+" : "") + code;
        }

        /** As the screen shows it: "Ctrl + Z", "+", "Espaço". */
        public String label() {
            String name = switch (code) {
                case "Add" -> "+";
                case "Subtract" -> "−";
                case "Space" -> "Espaço";
                case "Escape" -> "Esc";
                case "Back Space" -> "Apagar";
                default -> code.startsWith("Numpad ") ? "NumPad " + code.substring(7) : code;
            };
            return (ctrl ? "Ctrl + " : "") + (shift ? "Shift + " : "") + (alt ? "Alt + " : "") + name;
        }
    }

    private final Map<Action, Key> keys = new EnumMap<>(Action.class);

    private KeyMap() { reset(); }

    public static KeyMap defaults() { return new KeyMap(); }

    public static KeyMap load(String saved) {
        KeyMap k = new KeyMap();
        if (saved == null) return k;
        for (String pair : saved.split(";")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            Action a;
            try { a = Action.valueOf(pair.substring(0, eq).trim()); } catch (IllegalArgumentException e) { continue; }
            String v = pair.substring(eq + 1).trim();
            if (v.equals("-")) k.keys.put(a, null);
            else { Key key = Key.parse(v); if (key != null) k.set(a, key); }
        }
        return k;
    }

    public String save() {
        StringBuilder b = new StringBuilder();
        for (Action a : Action.values()) {
            if (b.length() > 0) b.append(';');
            Key k = keys.get(a);
            b.append(a.name()).append('=').append(k == null ? "-" : k.save());
        }
        return b.toString();
    }

    public void reset() {
        keys.clear();
        for (Action a : Action.values()) keys.put(a, a.usual());
    }

    public Key key(Action a) { return keys.get(a); }

    /** Gives {@code a} this key (null: none); whoever had it loses it. */
    public void set(Action a, Key key) {
        if (key != null) for (Action o : Action.values()) if (o != a && key.equals(keys.get(o))) keys.put(o, null);
        keys.put(a, key);
    }

    public Action action(String code, boolean ctrl, boolean shift, boolean alt) {
        Key pressed = new Key(code, ctrl, shift, alt);
        for (Action a : Action.values()) if (pressed.equals(keys.get(a))) return a;
        return null;
    }

    /** How many actions have another key than the usual one. */
    public int changed() {
        int n = 0;
        for (Action a : Action.values()) if (!java.util.Objects.equals(keys.get(a), a.usual())) n++;
        return n;
    }

    public KeyMap copy() { return load(save()); }

    public static String label(Key k) { return k == null ? "nenhum" : k.label(); }
}
