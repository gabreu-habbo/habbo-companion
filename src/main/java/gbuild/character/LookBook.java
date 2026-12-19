package gbuild.character;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/** Saved looks, kept in a file next to the app (unlimited, unlike the game's 10-slot wardrobe). */
public final class LookBook {

    private final Path file;
    private final List<Look> looks = new ArrayList<>();

    public LookBook(Path file) {
        this.file = file;
        try {
            if (Files.exists(file)) {
                JSONArray a = new JSONObject(Files.readString(file, StandardCharsets.UTF_8)).getJSONArray("looks");
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    String fig = o.optString("figure");
                    if (Look.validFigure(fig)) looks.add(new Look(o.optString("name"), Look.gender(o.optString("gender")), fig));
                }
            }
        } catch (IOException | RuntimeException e) {
            looks.clear();   // a broken file never stops the app
        }
    }

    public synchronized List<Look> all() { return List.copyOf(looks); }

    /** Saves (or replaces, same name ignoring case) and returns what was saved. */
    public synchronized Look save(String name, String gender, String figure) {
        if (!Look.validFigure(figure)) throw new IllegalArgumentException("figura inválida");
        String n = name == null ? "" : name.trim();
        if (n.isEmpty()) {
            int i = 1;
            while (find("Look " + i) >= 0) i++;
            n = "Look " + i;
        }
        Look l = new Look(n, Look.gender(gender), figure);
        int at = find(n);
        if (at >= 0) looks.set(at, l); else looks.add(l);
        write();
        return l;
    }

    public synchronized void remove(String name) {
        int at = find(name);
        if (at < 0) return;
        looks.remove(at);
        write();
    }

    private int find(String name) {
        for (int i = 0; i < looks.size(); i++) if (looks.get(i).name().equalsIgnoreCase(name)) return i;
        return -1;
    }

    private void write() {
        JSONArray a = new JSONArray();
        for (Look l : looks) a.put(new JSONObject().put("name", l.name()).put("gender", l.gender()).put("figure", l.figure()));
        try {
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, new JSONObject().put("looks", a).toString(2), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
