package gbuild.character;

import gbuild.profile.Profile;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Habbo's avatar pictures, loaded in the background, cropped to the drawing, kept for a while. FX thread only. */
final class AvatarImages {

    private final Map<String, Image> cache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Image> e) { return size() > 160; }
    };
    private final Map<String, List<Consumer<Image>>> waiting = new HashMap<>();

    void load(String url, Consumer<Image> done) {
        Image hit = cache.get(url);
        if (hit != null) { done.accept(hit); return; }
        List<Consumer<Image>> w = waiting.get(url);
        if (w != null) { w.add(done); return; }
        List<Consumer<Image>> list = new ArrayList<>(List.of(done));
        waiting.put(url, list);
        Image img = new Image(url, true);
        img.progressProperty().addListener((o, was, now) -> {
            if (now.doubleValue() < 1) return;
            waiting.remove(url);
            if (img.isError() || img.getPixelReader() == null) return;
            int w0 = (int) img.getWidth(), h0 = (int) img.getHeight();
            int[] argb = new int[w0 * h0];
            img.getPixelReader().getPixels(0, 0, w0, h0, PixelFormat.getIntArgbInstance(), argb, 0, w0);
            int[] b = Profile.opaqueBounds(argb, w0, h0);
            if (b == null) return;
            Image cut = new WritableImage(img.getPixelReader(), b[0], b[1], b[2], b[3]);
            cache.put(url, cut);
            list.forEach(c -> c.accept(cut));
        });
        img.errorProperty().addListener((o, was, err) -> { if (err) waiting.remove(url); });
    }
}
