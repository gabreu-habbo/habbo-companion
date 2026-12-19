package gbuild.presets;

import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.PresetConfigUtils;
import extension.tools.postconfig.ItemSource;
import furnidata.FurniDataTools;
import furnidata.details.FloorItemDetails;
import gbuild.copy.CopyRunner;
import gbuild.copy.GBuildPresetHost;
import gbuild.ghost.GhostController;
import gbuild.room.RoomModel;
import gearth.extensions.parsers.HPoint;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/**
 * Presets without chat steps: list/load files, show a loaded preset as a ghost (at a clicked tile or where it came from),
 * place it, and save the selection as a preset file.
 */
public final class PresetsController {

    public static final String NO_NAME = "Dê um nome ao preset.";
    public static final String BAD_NAME = "Nome com caractere proibido: < > : \" / \\ | ? *";
    public static final String EXISTS = "Já existe um preset com esse nome.";
    public static final String NOTHING_LOADED = "Escolha um preset primeiro.";
    public static final String NO_ORIGIN = "Este preset não guarda a posição original (arquivo antigo).";

    private final GhostController ghost;
    private final RoomModel room;
    private final GBuildPresetHost host;
    private final CopyRunner runner;
    private final Consumer<String> log;

    private volatile PresetConfig loaded;
    private volatile String loadedName;
    private volatile PresetConfig ghostCfg;
    private volatile String ghostName;

    public PresetsController(GhostController ghost, RoomModel room, GBuildPresetHost host, CopyRunner runner, Consumer<String> log) {
        this.ghost = ghost;
        this.room = room;
        this.host = host;
        this.runner = runner;
        this.log = log;
    }

    public static String nameProblem(String name) {
        if (name == null || name.isBlank()) return NO_NAME;
        if (!name.matches("[^<>:\"/\\\\|?*]*")) return BAD_NAME;
        return null;
    }

    public List<String> list() {
        return PresetConfigUtils.listPresets().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    public PresetConfig load(String name) {
        loaded = name == null ? null : PresetConfigUtils.loadPreset(name);
        loadedName = loaded == null ? null : name;
        int tiles = HelperTiles.strip(loaded);
        if (tiles > 0) log.accept(tiles + (tiles == 1 ? " lajota salva no preset ficou de fora" : " lajotas salvas no preset ficaram de fora")
                + ": o app usa a lajota do quarto para montar.");
        return loaded;
    }

    public PresetConfig loaded() { return loaded; }

    private volatile java.util.function.Predicate<String> excluded = c -> false;

    /** Classes left out of the preset's ghost (and so of what gets placed). */
    public void setExcluded(java.util.function.Predicate<String> p) { excluded = p == null ? c -> false : p; }

    /** Size of a furni class for the maquete (1x1 when unknown). */
    public int[] dims(String cls) {
        FurniDataTools f = host.getFurniDataTools();
        FloorItemDetails d = f == null || !f.isReady() ? null : f.getFloorItemDetails(cls);
        return d == null ? new int[]{1, 1} : new int[]{Math.max(1, d.xDim), Math.max(1, d.yDim)};
    }

    /** Whether the game knows this class (the ghost leaves the others out); true while the furnidata loads. */
    public boolean known(String cls) {
        FurniDataTools f = host.getFurniDataTools();
        return f == null || !f.isReady() || f.getFloorTypeId(cls) != null;
    }

    /** The loaded preset's ghost with its corner on (x, y). */
    public String showAt(int x, int y) {
        PresetConfig cfg = loaded;
        if (cfg == null) return NOTHING_LOADED;
        return show(cfg, loadedName, x, y);
    }

    /** Any preset (Preencher's copies) as the ghost with its corner on (x, y); Colocar places it as a preset. */
    public String showConfig(PresetConfig cfg, String name, int x, int y) {
        return show(cfg, name, x, y);
    }

    private String show(PresetConfig cfg, String name, int x, int y) {
        FurniDataTools f = host.getFurniDataTools();
        if (f == null || !f.isReady()) return "Ainda carregando os dados dos mobis.";
        if (!room.inRoom()) return "Entre num quarto primeiro.";
        java.util.function.Predicate<String> out = excluded;
        long left = cfg.getFurniture().stream().filter(p -> out.test(p.getClassName())).count();
        PresetGhost g = PresetGhost.of(cfg, new HPoint(x, y), room, c -> out.test(c) ? null : f.getFloorTypeId(c));
        String why = ghost.showPreset(g.pieces(), g.sources());
        if (why != null) return why;
        ghostCfg = g.cfg();
        ghostName = name;
        java.util.List<String> unknown = g.skipped().stream().filter(c -> !out.test(c)).toList();
        if (!unknown.isEmpty()) log.accept("Fora do fantasma (o jogo não conhece): " + String.join(", ", unknown));
        if (left > 0) log.accept(left + (left == 1 ? " mobi ficou de fora" : " mobis ficaram de fora") + " (tipos excluídos).");
        log.accept("Fantasma do preset " + name + ": " + g.pieces().size() + " peças. Mova, gire e Coloque.");
        return null;
    }

    public boolean hasOrigin() { return loaded != null && loaded.getOrigin() != null; }

    /** The ghost where the preset was exported from (Encaixar). */
    public String fit() {
        PresetConfig cfg = loaded;
        if (cfg == null) return NOTHING_LOADED;
        if (cfg.getOrigin() == null) return NO_ORIGIN;
        return showAt(cfg.getOrigin().getX(), cfg.getOrigin().getY());
    }

    public String place(ItemSource source, boolean incomplete, Consumer<String> status) {
        return runner.startPreset(ghost, ghostCfg, ghostName, source, incomplete, status);
    }

    /** Saves these floor furni as preset {@code name} (wireds read from the room; links outside are dropped). */
    public String save(Collection<Integer> ids, String name, Consumer<String> done) { return save(ids, name, null, done); }

    /** @param floorPlan the room's floor code to keep with the preset (whole room), or null */
    public String save(Collection<Integer> ids, String name, String floorPlan, Consumer<String> done) {
        String why = nameProblem(name);
        if (why != null) return why;
        String n = name.trim();
        if (list().contains(n)) return EXISTS;
        if (ids.isEmpty()) return "Escolha mobis de chão (ou use Área ou Quarto).";
        Thread t = new Thread(() -> {
            host.ensureLoaded();
            host.getExporter().exportIds(ids, false,
                    cfg -> { if (floorPlan != null && !floorPlan.isEmpty()) cfg.setFloorPlan(floorPlan); HelperTiles.strip(cfg); done.accept(PresetConfigUtils.savePreset(n, cfg)
                            ? "Preset salvo: " + n + " (" + cfg.getFurniture().size() + " mobis)"
                            : "Não consegui gravar o arquivo do preset."); },
                    fail -> done.accept("Preset não salvo: " + fail));
        }, "gbuild-export");
        t.setDaemon(true);
        t.start();
        return null;
    }
}
