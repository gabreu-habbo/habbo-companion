package gbuild.copy;

import extension.tools.GPresetExporter;
import extension.tools.GPresetImporter;
import extension.tools.PresetHost;
import extension.tools.importutils.ImportListener;
import extension.tools.importutils.ImportReport;
import extension.tools.postconfig.ItemSource;
import extension.tools.postconfig.PostConfig;
import extension.tools.presetconfig.PresetConfig;
import gbuild.ghost.GhostController;
import gbuild.ghost.GhostController.CopyView;
import gbuild.ghost.GhostMode;
import gbuild.ghost.GhostPiece;
import gbuild.room.RoomModel;
import gearth.extensions.parsers.HPoint;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * "Colocar cópia": the selection becomes a preset in memory (wired read with G-Presets' exporter), the preset is put
 * at the ghost (CopyTransform) and placed as new furni by G-Presets' importer. The originals are never touched.
 */
public final class CopyRunner {

    public static final String NOT_COPY = "Ative o fantasma no modo Copiar primeiro.";
    public static final String BUSY = "Já está copiando.";
    public static final String ALL_RED = "Nenhuma peça para copiar (todas vermelhas).";
    public static final String NO_PRESET_GHOST = "Mostre o fantasma do preset primeiro.";
    private static final long EXPORT_TIMEOUT_MS = 120_000;

    private final PresetHost host;
    private final GPresetExporter exporter;
    private final GPresetImporter importer;
    private final RoomModel room;
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile boolean stopped;
    private volatile Runnable onEnd = () -> {};

    public CopyRunner(PresetHost host, GPresetExporter exporter, GPresetImporter importer, RoomModel room) {
        this.host = host;
        this.exporter = exporter;
        this.importer = importer;
        this.room = room;
    }

    private volatile java.util.function.Supplier<List<HiddenAreas.Area>> hiddenAreas = List::of;

    public boolean running() { return running.get(); }

    /** The room's area hiders: furni are never dropped where one hides them. */
    /** Each furni type's {width, length}, to know which squares room furni cover. */
    public void setDims(java.util.function.IntFunction<int[]> d) { dims = d; }
    private volatile java.util.function.IntFunction<int[]> dims = t -> new int[]{1, 1};

    public void setHiddenAreas(java.util.function.Supplier<List<HiddenAreas.Area>> areas) { hiddenAreas = areas; }

    /** Runs on the copy thread after it ends (running() is already false). */
    public void setOnEnd(Runnable r) { onEnd = r; }

    /** Starts the copy on its own thread; returns why it cannot start, or null. Progress and the end go to status. */
    public String start(GhostController ghost, ItemSource source, boolean incomplete, Consumer<String> status) {
        Optional<CopyView> v = ghost.copyView();
        if (v.isEmpty() || v.get().mode() != GhostMode.COPY) return NOT_COPY;
        if (running.get()) return BUSY;
        CopyView view = v.get();
        List<Integer> ids = new ArrayList<>();
        for (GhostPiece p : view.now().pieces()) if (!view.red().contains(p.realId())) ids.add(p.realId());
        if (ids.isEmpty()) return ALL_RED;
        if (!running.compareAndSet(false, true)) return BUSY;
        stopped = false;
        host.setAllowIncompleteBuilds(incomplete);
        Thread t = new Thread(() -> {
            try {
                run(ghost, view, ids, source, status);
            } catch (RuntimeException e) {
                status.accept("Cópia parada por erro: " + e.getMessage());
            } finally {
                running.set(false);
                onEnd.run();
            }
        }, "gbuild-copy");
        t.setDaemon(true);
        t.start();
        return null;
    }

    /** Parar: nothing more is sent; what is placed stays. */
    public void stop() {
        stopped = true;
        importer.stop();
    }

    /**
     * Places a preset shown with {@link GhostController#showPreset}: {@code cfg} is PresetGhost's copy (its sourceIds
     * point at the ghost's pieces). Same steps as a copy, without reading the room. Messages start with "Preset".
     */
    public String startPreset(GhostController ghost, PresetConfig cfg, String name, ItemSource source, boolean incomplete,
                              Consumer<String> status) {
        Optional<CopyView> v = ghost.copyView();
        if (cfg == null || v.isEmpty() || v.get().mode() != GhostMode.COPY) return NO_PRESET_GHOST;
        CopyView view = v.get();
        if (view.now().pieces().stream().allMatch(p -> view.red().contains(p.realId()))) return ALL_RED;
        if (!running.compareAndSet(false, true)) return BUSY;
        stopped = false;
        host.setAllowIncompleteBuilds(incomplete);
        Thread t = new Thread(() -> {
            try {
                host.ensureLoaded();
                place(ghost, view, cfg, source, "Preset", "Importar " + name, status);
            } catch (RuntimeException e) {
                status.accept("Preset parado por erro: " + e.getMessage());
            } finally {
                running.set(false);
                onEnd.run();
            }
        }, "gbuild-preset");
        t.setDaemon(true);
        t.start();
        return null;
    }

    private void run(GhostController ghost, CopyView view, List<Integer> ids, ItemSource source, Consumer<String> status) {
        host.ensureLoaded();

        CompletableFuture<PresetConfig> exported = new CompletableFuture<>();
        exporter.exportIds(ids, exported::complete, why -> exported.completeExceptionally(new IllegalStateException(why)));
        int toRead = exporter.exportIdsPending(), shown = -1;
        long end = System.currentTimeMillis() + EXPORT_TIMEOUT_MS;
        while (!exported.isDone()) {
            if (stopped || System.currentTimeMillis() > end) {
                exporter.reset();
                status.accept(stopped ? "Cópia parada: 0 mobis colocados." : "Cópia parada: os wireds não responderam.");
                return;
            }
            int read = toRead - exporter.exportIdsPending();
            if (toRead > 0 && read != shown) status.accept("Lendo wireds " + (shown = read) + "/" + toRead);
            sleep(100);
        }
        PresetConfig cfg;
        try {
            cfg = exported.get();
        } catch (Exception e) {
            status.accept("Cópia não começou: " + (e.getCause() != null ? e.getCause().getMessage() : e.getMessage()));
            return;
        }
        if (stopped) { status.accept("Cópia parada: 0 mobis colocados."); return; }
        place(ghost, view, cfg, source, "Cópia", "Colocar cópia", status);
    }

    /** From the preset in memory to furni in the room. what = "Cópia" | "Preset" (start of every message). */
    private void place(GhostController ghost, CopyView view, PresetConfig cfg, ItemSource source, String what, String undoLabel,
                       Consumer<String> status) {
        CopyTransform.Result r = CopyTransform.apply(cfg, view.now(), view.start(), view.red());
        HPoint root = r.root();
        if (stopped) { status.accept(what + (what.equals("Cópia") ? " parada" : " parado") + ": 0 mobis colocados."); return; }
        // dropped in the room's free back corner (never on wireds, nor where the preset or copy goes); near the
        // ghost only when the corner has no room
        List<HiddenAreas.Area> hidden = hiddenAreas.get();
        Optional<int[][]> spots = HiddenAreas.cornerSpots(room, view.occupied(), dims, hidden)
                .or(() -> HiddenAreas.dropSpots(room, view.occupied(), root.getX(), root.getY(), hidden));
        if (spots.isEmpty()) {
            status.accept(what + " não começou: sem quadrado livre (fora de ocultador) perto do fantasma.");
            return;
        }
        Optional<int[]> reserved = Optional.of(spots.get()[0]), spot = Optional.of(spots.get()[1]);

        PostConfig post = new PostConfig();
        post.setItemSource(source);
        CompletableFuture<ImportReport> done = new CompletableFuture<>();
        String why = importer.start(r.cfg(), root, new HPoint(reserved.get()[0], reserved.get()[1]),
                new HPoint(spot.get()[0], spot.get()[1]), post, true, new ImportListener() {
                    @Override public void progress(String stage, int d, int total) { status.accept(stage + " " + d + "/" + total); }
                    @Override public void finished(ImportReport report) { done.complete(report); }
                    @Override public void detail(String line) { status.accept(line); }
                });
        if (why != null) { status.accept(what + " não começou: " + why); return; }

        ImportReport report;
        try {
            report = done.get(30, TimeUnit.MINUTES);
        } catch (Exception e) {
            importer.stop();
            status.accept(what + " parado: sem resposta do importador.");
            return;
        }
        ghost.pushPlaced(undoLabel + " (" + report.placed() + " mobis)", report.placedIds());
        String ok = what.equals("Cópia") ? "Cópia pronta: " : "Preset colocado: ";
        String halt = what.equals("Cópia") ? "Cópia parada: " : "Preset parado: ";
        if (stopped) status.accept(halt + report.placed() + " mobis colocados.");
        else status.accept(ok + report.placed() + " mobis, " + report.wireds() + " wireds");
        grouped(report.failures()).forEach(status);
        r.warnings().forEach(status);
    }

    /** The same line said several times becomes one line ending in "(3×)", in the order first said. */
    static List<String> grouped(List<String> lines) {
        Map<String, Integer> n = new LinkedHashMap<>();
        for (String l : lines) n.merge(l, 1, Integer::sum);
        List<String> out = new ArrayList<>();
        n.forEach((l, c) -> out.add(c > 1 ? l + " (" + c + "×)" : l));
        return out;
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
