package gbuild.presets;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Filters preset names by what is typed: every word must appear, in any order, ignoring case and accents. Pure. */
public final class PresetSearch {

    private PresetSearch() {}

    public static List<String> filter(List<String> names, String query) {
        String q = plain(query == null ? "" : query).trim();
        if (q.isEmpty()) return List.copyOf(names);
        String[] words = q.split("\\s+");
        List<String> out = new ArrayList<>();
        for (String n : names) {
            String p = plain(n);
            boolean all = true;
            for (String w : words) if (!p.contains(w)) { all = false; break; }
            if (all) out.add(n);
        }
        return out;
    }

    static String plain(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
