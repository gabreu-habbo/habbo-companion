package gbuild.selection;

import gbuild.room.FloorFurni;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntFunction;

/**
 * "Deixar de fora": furni classes left out of Área and Quarto picks (Mover, Copiar, Exportar) and of a preset's ghost
 * (Importar). By class name, so the same list works in any room and for presets. Thread-safe.
 */
public final class TypeFilter {

    private final Set<String> out = new TreeSet<>();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    public void addListener(Runnable r) { listeners.add(r); }

    public synchronized boolean excluded(String cls) { return cls != null && out.contains(cls); }

    public synchronized Set<String> excluded() { return Set.copyOf(out); }

    public synchronized boolean isEmpty() { return out.isEmpty(); }

    public synchronized int size() { return out.size(); }

    public void set(String cls, boolean exclude) {
        boolean changed;
        synchronized (this) { changed = exclude ? out.add(cls) : out.remove(cls); }
        if (changed) listeners.forEach(Runnable::run);
    }

    public void clear() {
        boolean changed;
        synchronized (this) { changed = !out.isEmpty(); out.clear(); }
        if (changed) listeners.forEach(Runnable::run);
    }

    /** Ids of the furni whose class is not left out (a class not known yet is kept). */
    public Set<Integer> keep(Collection<FloorFurni> furni, IntFunction<String> classOf) {
        Set<Integer> ids = new LinkedHashSet<>();
        for (FloorFurni f : furni) if (!excluded(classOf.apply(f.typeId()))) ids.add(f.id());
        return ids;
    }

    public synchronized String save() { return String.join(",", out); }

    public static TypeFilter load(String saved) {
        TypeFilter f = new TypeFilter();
        if (saved != null)
            for (String c : saved.split(",")) if (!c.isBlank()) f.out.add(c.trim());
        return f;
    }
}
