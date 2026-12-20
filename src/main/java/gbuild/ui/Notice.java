package gbuild.ui;

import java.text.Normalizer;
import java.util.List;

/** How a message should look: from what it says, so every old message gets a colour without being touched. */
public final class Notice {

    public enum Tone { ERROR, WARN, OK, PROMPT, INFO }

    private static final List<String> ERROR_WORDS = List.of("erro", "falhou", "nao consegui", "nao deu", "nao aceitou",
            "nao salvo", "nao comecou", "precisa poder editar", "invalid");
    private static final List<String> WARN_STARTS = List.of("nao ", "nada para", "isso ", "esse ", "essa ", "entre num",
            "conecte", "escolha", "uma acao por segundo", "ainda nao", "selecao travada", "fora do fantasma",
            "o habbo fechou", "aviso do motor", "o fantasma ja", "g-presets nao", "g-earth desconectou");
    private static final List<String> OK_WORDS = List.of("salvo", "copiad", "conectado", "carregados", "alocado",
            "desfeito", "trocado", "apagado", "dancando", "vestindo", "pronto", "colocad", "importad", "lida");
    private static final List<String> PROMPT_STARTS = List.of("clique", "agora o outro canto");

    private Notice() { }

    public static Tone toneOf(String text) {
        if (text == null || text.isBlank()) return Tone.INFO;
        String t = plain(text);
        for (String w : ERROR_WORDS) if (t.contains(w)) return Tone.ERROR;
        for (String w : WARN_STARTS) if (t.startsWith(w)) return Tone.WARN;
        for (String w : PROMPT_STARTS) if (t.startsWith(w)) return Tone.PROMPT;
        for (String w : OK_WORDS) if (t.contains(w)) return Tone.OK;
        return Tone.INFO;
    }

    private static final java.util.regex.Pattern STEP = java.util.regex.Pattern.compile(".* — \\d+ de \\d+.*");
    private static final java.util.regex.Pattern COUNT =
            java.util.regex.Pattern.compile("(Lendo wireds|Colocando|Configurando wireds|Movendo) \\d+/\\d+");
    private static final List<String> PHASES = List.of("Adding furniture...", "Carregando o inventário...",
            "Carregando os dados do quarto...", "Configurando os fundos de anúncio...", "Configurando os wireds...",
            "Levando os mobis para o lugar...", "Preset montado.");

    /**
     * A step of placing a preset or copy (each furni, each wired, each phase): not a notice of its own. The start,
     * the end and any problem are.
     */
    public static boolean progress(String text) {
        if (text == null) return false;
        String t = text.strip();
        return STEP.matcher(t).matches() || COUNT.matcher(t).matches() || t.startsWith("↳")
                || t.startsWith("Lajota posta no quadrado") || PHASES.contains(t);
    }

    /** A notice is cut when it is longer than this: past it, it stops at its first pause. */
    private static final int SHORT = 42;

    /**
     * What the pill shows: straight to the point. The first sentence of the first line, without its full stop; a
     * long one stops at its first pause (": ", ", ", " (", " — "); a start too short to say anything ("Pronto.")
     * takes the next sentence with it. The whole text stays in the Registro.
     */
    public static String brief(String text) {
        if (text == null) return "";
        String line = text.strip().lines().findFirst().orElse("").strip();
        String[] first = sentence(line);
        String s = first[0];
        if (s.length() < 10 && !first[1].isEmpty()) s = s + ". " + sentence(first[1])[0];
        if (s.length() > SHORT) {
            int cut = -1;
            for (String p : new String[]{": ", ", ", " (", " — "}) {
                int i = s.indexOf(p, 8);
                if (i >= 0 && (cut < 0 || i < cut)) cut = i;
            }
            if (cut > 0) s = s.substring(0, cut);
        }
        return s.strip();
    }

    /** True when the pill leaves part of the text out (the Registro then keeps it whole). */
    public static boolean cut(String text) {
        if (text == null || text.isBlank()) return false;
        String whole = text.strip();
        if (whole.endsWith(".") && !whole.endsWith("...")) whole = whole.substring(0, whole.length() - 1);
        return !brief(text).equals(whole);
    }

    /** The first sentence (its "..." becomes "…", a final "." goes away) and what follows it. */
    private static String[] sentence(String line) {
        for (int i = 0; i < line.length(); i++) {
            if (line.startsWith("...", i) && (i + 3 >= line.length() || line.charAt(i + 3) == ' '))
                return new String[]{line.substring(0, i) + "…", line.substring(Math.min(line.length(), i + 3)).strip()};
            char c = line.charAt(i);
            if ((c == '.' || c == '!' || c == '?') && (i + 1 >= line.length() || line.charAt(i + 1) == ' ')) {
                String head = c == '.' ? line.substring(0, i) : line.substring(0, i + 1);
                return new String[]{head, line.substring(i + 1).strip()};
            }
        }
        return new String[]{line, ""};
    }

    private static String plain(String s) {
        return Normalizer.normalize(s.strip().toLowerCase(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
