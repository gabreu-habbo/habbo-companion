package gbuild.ui;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Pictures that are fetched in the background: a row asks for its picture once, gets it at once when it is already
 * known, and otherwise gets it when {@link #arrived} is called after it loads. Used on the JavaFX thread only.
 */
public final class LatePictures<T> {

    private record Wanted<T>(String key, Consumer<T> show) {}

    private final Function<String, T> lookup;
    private final List<Wanted<T>> waiting = new ArrayList<>();

    public LatePictures(Function<String, T> lookup) { this.lookup = lookup; }

    public void show(String key, Consumer<T> show) {
        T now = lookup.apply(key);
        if (now != null) show.accept(now);
        else waiting.add(new Wanted<>(key, show));
    }

    /** Some picture finished loading: fills in the rows that were waiting for it. */
    public void arrived() {
        for (Iterator<Wanted<T>> it = waiting.iterator(); it.hasNext(); ) {
            Wanted<T> w = it.next();
            T now = lookup.apply(w.key());
            if (now != null) { w.show().accept(now); it.remove(); }
        }
    }

    /** The rows were rebuilt: the old ones no longer wait. */
    public void clear() { waiting.clear(); }
}
