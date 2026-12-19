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

    private static String plain(String s) {
        return Normalizer.normalize(s.strip().toLowerCase(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
