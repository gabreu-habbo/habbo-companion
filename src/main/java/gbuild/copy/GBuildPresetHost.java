package gbuild.copy;

import extension.logger.Logger;
import extension.tools.GPresetExporter;
import extension.tools.PresetHost;
import extension.tools.StackTileSetting;
import furnidata.FurniDataTools;
import game.FloorState;
import game.Inventory;
import game.RoomPermissions;
import gbuild.ghost.GhostController;
import gbuild.ghost.GhostPiece;
import gearth.extensions.ExtensionBase;
import gearth.extensions.IExtension;
import gearth.extensions.parsers.HFloorItem;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Runs the G-Presets engine inside G-Build: no chat commands, messages to the G-Build log, the stack tile chosen by
 * the ghost, and the ghost's originals out of the engine's reach.
 */
public final class GBuildPresetHost implements PresetHost {

    private static final long LOAD_WAIT_MS = 5000;

    private final ExtensionBase ext;
    private final Consumer<String> log;
    private final Supplier<GhostController> ghost;
    private final Logger logger;
    private final FloorState floor;
    private final Inventory inventory;
    private final RoomPermissions permissions;
    private final GPresetExporter exporter;
    private volatile FurniDataTools furniData;
    private volatile boolean incomplete;
    private final java.util.function.IntFunction<java.util.Optional<HFloorItem>> known;

    /** Must be built in initExtension: the engine registers its packet listeners here. */
    public GBuildPresetHost(ExtensionBase ext, Consumer<String> log, Supplier<GhostController> ghost) {
        this(ext, log, ghost, id -> java.util.Optional.empty());
    }

    /** @param known G-Build's own copy of the room's floor items, used when the engine missed one. */
    public GBuildPresetHost(ExtensionBase ext, Consumer<String> log, Supplier<GhostController> ghost,
                            java.util.function.IntFunction<java.util.Optional<HFloorItem>> known) {
        this.known = known;
        this.ext = ext;
        this.log = log;
        this.ghost = ghost;
        this.logger = new Logger() {
            @Override public void log(String s, String className) { if ("red".equalsIgnoreCase(className)) log.accept(s); }
            @Override public void logNoNewline(String s, String className) { log(s, className); }
        };
        this.floor = new FloorState(ext, logger, () -> {}, () -> {});
        this.inventory = new Inventory(ext, logger, () -> {});
        this.permissions = new RoomPermissions(ext, logger, () -> {});
        this.exporter = new GPresetExporter(this);
    }

    public void setFurniData(FurniDataTools f) { furniData = f; }

    @Override public IExtension ext() { return ext; }
    @Override public boolean chatCommands() { return false; }
    @Override public void sendVisualChatInfo(String text) { log.accept(text); }
    @Override public FloorState getFloorState() { return floor; }
    @Override public FurniDataTools getFurniDataTools() { return furniData; }
    @Override public boolean furniDataReady() { FurniDataTools f = furniData; return f != null && f.isReady(); }
    @Override public Inventory getInventory() { return inventory; }
    @Override public RoomPermissions getPermissions() { return permissions; }

    /**
     * The stack tile for the engine: the ghost's (from the engine's room data, else from G-Build's, which the engine
     * can miss), else any the engine sees. Both keep their own copy of the room, so one alone saying "none" while a
     * tile stands there must not stop an import.
     */
    static HFloorItem pickStackTile(int ghostId, java.util.function.IntFunction<HFloorItem> engine,
                                    java.util.function.IntFunction<java.util.Optional<HFloorItem>> known,
                                    Supplier<HFloorItem> anyInEngine) {
        if (ghostId >= 0) {
            HFloorItem f = engine.apply(ghostId);
            if (f != null) return f;
            f = known.apply(ghostId).orElse(null);
            if (f != null) return f;
        }
        return anyInEngine.get();
    }

    @Override public HFloorItem stackTile() {
        GhostController g = ghost.get();
        int id = g == null ? -1 : g.stackTile();
        return pickStackTile(id, i -> floor.inRoom() ? floor.furniFromId(i) : null, known, this::anyEngineStackTile);
    }

    /** The smallest stack tile in the engine's room data that the engine may move, or null. */
    private HFloorItem anyEngineStackTile() {
        FurniDataTools f = furniData;
        if (f == null || !f.isReady() || !floor.inRoom()) return null;
        Set<Integer> skip = untouchable();
        for (StackTileSetting s : StackTileSetting.values())
            for (HFloorItem t : floor.getItemsFromType(f, s.getClassName()))
                if (!skip.contains(t.getId())) return t;
        return null;
    }

    @Override public StackTileSetting getStackTileSetting() {
        HFloorItem tile = stackTile();
        FurniDataTools f = furniData;
        if (tile == null || f == null) return StackTileSetting.Small;
        StackTileSetting s = StackTileSetting.fromClassName(f.getFloorItemName(tile.getTypeId()));
        return s == null ? StackTileSetting.Small : s;
    }

    @Override public boolean allowIncompleteBuilds() { return incomplete; }
    @Override public void setAllowIncompleteBuilds(boolean allow) { incomplete = allow; }
    @Override public boolean shouldExportWired() { return true; }
    /** G-Presets uses 3x (ping + 10); G-Build does not measure ping, so a safe fixed wait. */
    @Override public int getSafeFeedbackTimeout() { return 300; }
    @Override public Logger getLogger() { return logger; }
    @Override public void updateInstalledPresets() { }
    @Override public GPresetExporter getExporter() { return exporter; }

    @Override public Set<Integer> untouchable() {
        Set<Integer> out = new HashSet<>();
        GhostController g = ghost.get();
        if (g != null) g.copyView().ifPresent(v -> { for (GhostPiece p : v.start().pieces()) out.add(p.realId()); });
        return out;
    }

    /**
     * Started inside a room, the engine has no room data and no inventory yet: asks for them once (as G-Presets'
     * buttons do) and waits a little.
     */
    @Override public void ensureLoaded() {
        if (!floor.inRoom()) {
            log.accept("Carregando os dados do quarto...");
            floor.requestRoom(ext);
            waitFor(floor::inRoom);
        }
        if (inventory.getState() != Inventory.InventoryState.LOADED) {
            log.accept("Carregando o inventário...");
            inventory.requestInventory();
            waitFor(() -> inventory.getState() == Inventory.InventoryState.LOADED);
        }
    }

    private static void waitFor(java.util.function.BooleanSupplier ok) {
        long end = System.currentTimeMillis() + LOAD_WAIT_MS;
        while (!ok.getAsBoolean() && System.currentTimeMillis() < end) {
            try { Thread.sleep(100); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        }
    }
}
