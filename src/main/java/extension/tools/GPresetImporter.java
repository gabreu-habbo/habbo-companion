package extension.tools;


import extension.parsers.HWiredVariable;
import extension.tools.importutils.*;
import extension.tools.postconfig.ItemSource;
import extension.tools.postconfig.PostConfig;
import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.ads_bg.PresetAdsBackground;
import extension.tools.presetconfig.binding.PresetWiredFurniBinding;
import extension.tools.presetconfig.furni.PresetFurni;
import extension.tools.presetconfig.recolorable.PresetRecolorable;
import extension.tools.presetconfig.wired.*;
import furnidata.FurniDataTools;
import game.FloorState;
import game.Inventory;
import gearth.extensions.parsers.HFloorItem;
import gearth.extensions.parsers.HInventoryItem;
import gearth.extensions.parsers.HPoint;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;
import utils.StateExtractor;
import utils.Utils;

import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public class GPresetImporter {

    private final Object lock = new Object();

    private PresetHost extension;
    private List<String> needVariableIds = new java.util.concurrent.CopyOnWriteArrayList<>();
    private int variablesProcessed;
    private int variablesToProcess;
    private List<Integer> referenceVariables = new ArrayList<>();


    public enum BuildingImportState {
        NONE,

        // select a location ingame that will be used to move furniture to that need state adjustments
        // preferably your character stands next to it (for manipulating states for furni like switches)
        // the location may not contain any furniture
        AWAITING_UNOCCUPIED_SPACE,

        AWAITING_ROOT_LOCATION,

        ADD_UNSTACKABLES,   // add directly to correct location

        // find a position for the magic stack tile

        ADD_FURNITURE,      // add to placeholder location (magic stack tile)

        // check if all furniture were placed

        SETUP_ADS,
        SETUP_WIRED,
        MOVE_FURNITURE      // move to correct location
    }

    private PresetConfig presetConfig = null;
    private PostConfig postConfig = new PostConfig();


    private PresetConfig workingPresetConfig = null;
//    private PostConfig workingPostConfig = null;


    private Map<Integer, Integer> realFurniIdMap = null;
    private Set<Integer> externalIds = Set.of();
    private final Map<String, String> realVariableIdMap = new HashMap<>();

    // expect furni drops on location described by key(string) -> "x|y|typeId"
    private Map<String, LinkedList<Integer>> expectFurniDrops = null;
    private volatile BuildingImportState state = BuildingImportState.NONE; // Parar is read by the import thread


    private volatile int mainStackTile = -1;
    private volatile int mainStackDimensions = 0;
    private HPoint reservedSpace = null;
    private HPoint rootLocation = null;
    private HPoint stackTileLocation = null;

    private List<StackTileInfo> allAvailableStackTiles = null;
//    private HPoint originalStackTileLocation = new HPoint(0, 0); // move back after movements

    private int heightOffset = 0;

    // import started from code (start): who follows it, where stackables are dropped, what it did
    private volatile ImportListener listener = null;
    private volatile HPoint fixedStackSpot = null;
    private final List<String> failures = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final List<Integer> placedIds = new java.util.concurrent.CopyOnWriteArrayList<>();
    private volatile int dropsDone = 0, totalDrops = 0, wiredsSaved = 0;
    private final java.util.concurrent.atomic.AtomicBoolean reported = new java.util.concurrent.atomic.AtomicBoolean(true);

    public GPresetImporter(PresetHost extension) {
        this.extension = extension;

        if (extension.chatCommands()) extension.intercept(HMessage.Direction.TOSERVER, "Chat", this::onChat);
        if (extension.chatCommands()) extension.intercept(HMessage.Direction.TOSERVER, "MoveAvatar", this::moveAvatar);

        extension.intercept(HMessage.Direction.TOCLIENT, "ObjectAdd", this::onObjectAdd);
        extension.intercept(HMessage.Direction.TOCLIENT, "WiredAllVariablesDiffs", this::onWiredAllVariables);

        extension.intercept(HMessage.Direction.TOSERVER, "PlaceObject", this::maybeBlockPlacements);
        extension.intercept(HMessage.Direction.TOSERVER, "BuildersClubPlaceRoomItem", this::maybeBlockPlacements);

        extension.intercept(HMessage.Direction.TOSERVER, "MoveObject", this::blockFurniAdjustments);
        extension.intercept(HMessage.Direction.TOSERVER, "UseFurniture", this::blockFurniAdjustments);
        extension.intercept(HMessage.Direction.TOSERVER, "SetCustomStackingHeight", this::blockFurniAdjustments);
        extension.intercept(HMessage.Direction.TOSERVER, "UpdateCondition", this::blockFurniAdjustments);
        extension.intercept(HMessage.Direction.TOSERVER, "UpdateTrigger", this::blockFurniAdjustments);
        extension.intercept(HMessage.Direction.TOSERVER, "UpdateAction", this::blockFurniAdjustments);
        extension.intercept(HMessage.Direction.TOSERVER, "UpdateAddon", this::blockFurniAdjustments);
        extension.intercept(HMessage.Direction.TOSERVER, "UpdateSelector", this::blockFurniAdjustments);

        extension.intercept(HMessage.Direction.TOCLIENT, "WiredSaveSuccess", this::wiredSaved);
    }

    private void onWiredAllVariables(HMessage hMessage) {
        if (state == BuildingImportState.SETUP_WIRED) {
            HPacket packet = hMessage.getPacket();
            int _allVariablesHash = packet.readInteger();
            boolean isLastChunk = packet.readBoolean();

            int removedVariablesLength = packet.readInteger();
            for(int i = 0; i < removedVariablesLength; i++) {
                packet.readLong();
            }

            HashSet<HWiredVariable> variables = new HashSet<>();

            int count = packet.readInteger();
            for(int i = 0; i < count; i++) {
                int addedOrUpdated = packet.readInteger();
                variables.add(new HWiredVariable(packet));
            }

            if(workingPresetConfig != null && workingPresetConfig.getPresetWireds() != null) {
                HashMap<String, String> map = workingPresetConfig.getPresetWireds().getVariablesMap();

                for(HWiredVariable newVar : variables) {
                    Optional<Map.Entry<String, String>> op = map.entrySet().stream().filter(k -> k.getKey().equals(newVar.name)).findFirst();
                    op.ifPresent(stringStringEntry -> realVariableIdMap.put(stringStringEntry.getValue(), newVar.id));
                }

                for (PresetWiredVariable origVar : workingPresetConfig.getPresetWireds().getVariables()) {
                    for(HWiredVariable newVar : variables) {
                        if(newVar.name.equals(origVar.getStringConfig())) {
                            realVariableIdMap.put(origVar.variableId, newVar.id);
                        }
                    }
                }
            }

            for(String id : realVariableIdMap.keySet()) {
                needVariableIds.remove(id);
            }

            if(needVariableIds.isEmpty()) {
                wiredVariableConfirmation.release();
            }

        }
    }

    private void blockFurniAdjustments(HMessage message) {
        synchronized (lock) {
            if (state == BuildingImportState.SETUP_WIRED || state == BuildingImportState.MOVE_FURNITURE) {
                message.setBlocked(true);
                extension.sendVisualChatInfo("Não mexa nos mobis enquanto o preset é colocado.");
            }
        }
    }

    private void maybeBlockPlacements(HMessage hMessage) {
        synchronized (lock) {
            if (state != BuildingImportState.NONE) {
                hMessage.setBlocked(true);
                extension.sendVisualChatInfo("Não dá para pôr mobis enquanto o preset é colocado. Espere ou pare.");
            }
        }
    }

    private boolean isPlacing() {
        return state == BuildingImportState.ADD_UNSTACKABLES || state == BuildingImportState.ADD_FURNITURE;
    }

    private void onObjectAdd(HMessage hMessage) {
        synchronized (lock) {
            if (isPlacing()) {
                HFloorItem item = new HFloorItem(hMessage.getPacket());
//                String classname = extension.getFurniDataTools().getFloorItemName(item.getTypeId());
                String dropKey = String.format("%d|%d|%d",
                        item.getTile().getX(), item.getTile().getY(), item.getTypeId());

                LinkedList<Integer> awaitMatchingDropIds = expectFurniDrops.get(dropKey);
                if (awaitMatchingDropIds != null && !awaitMatchingDropIds.isEmpty()) {
                    int assignedFurniId = awaitMatchingDropIds.pollFirst();
                    realFurniIdMap.put(assignedFurniId, item.getId());
                    placedIds.add(item.getId());

//                    if (classname != null && classname.equals("ads_background")) {
//                        PresetAdsBackground ads = workingPresetConfig.getAdsBackgrounds().stream().filter(a -> a.getFurniId() == assignedFurniId).findFirst().orElse(null);
//                        if (ads != null) {
//
//                        }
//                    }

                    if (awaitMatchingDropIds.isEmpty()) {
                        expectFurniDrops.remove(dropKey);
                    }
                }
            }
        }
    }

    public boolean isReady() {
        return extension.getFloorState().inRoom() && extension.furniDataReady() &&
                extension.getInventory().getState() == Inventory.InventoryState.LOADED && extension.stackTile() != null &&
                presetConfig != null &&
                extension.getPermissions().canMoveFurni() && (!extension.shouldExportWired() || extension.getPermissions().canModifyWired());
    }

    private void onChat(HMessage hMessage) {
        synchronized (lock) {
            String text = hMessage.getPacket().readString();
            if (text.startsWith(":ip") || text.startsWith(":importpreset")) {
                hMessage.setBlocked(true);

                if (state != BuildingImportState.NONE) {
                    extension.sendVisualChatInfo("Already importing preset.. finish up or abort first");
                }
                else if (!isReady()) {
                    if (presetConfig == null) {
                        extension.sendVisualChatInfo("ERROR: select the preset first");
                    }
                    else {
                        extension.sendVisualChatInfo("ERROR: extension not fully initialized yet");
                    }
                }
                else {
                    prepare();
                    try {
                        String[] split = text.split(" ", 2);
                        String[] loc = split[1].split(", ?");
                        int rootX = Integer.parseInt(loc[0]);
                        int rootY = Integer.parseInt(loc[1]);
                        rootLocation = new HPoint(rootX, rootY);
                    }
                    catch (Exception ignore) {}
                }

            }

            if (text.equals(":abort") || text.equals(":a")) {
                hMessage.setBlocked(true);

                if (state != BuildingImportState.NONE) {
                    state = BuildingImportState.NONE;
                    extension.sendVisualChatInfo("Successfully aborted importing");
                }
            }

        }
    }

    private void prepare() {
        if (presetConfig != null) {
//            workingPostConfig = postConfig;
            workingPresetConfig = new PresetConfig(presetConfig.toJsonObject());

            realFurniIdMap = workingPresetConfig.applyPostConfig(postConfig);
            expectFurniDrops = new HashMap<>();
            inventoryCache.clear();
            rootLocation = null;
            referenceVariables = new ArrayList<>();

            // check if user has enough furniture / BC items available (depending on settings)
            FurniDataTools furniData = extension.getFurniDataTools();
            List<FurniDropInfo> fakeDropInfo = new ArrayList<>();
            for (PresetFurni f : workingPresetConfig.getFurniture()) {
                fakeDropInfo.add(new FurniDropInfo(-1, -1, furniData.getFloorTypeId(f.getClassName()), postConfig.getItemSource(), -1, ""));
                if (f.getClassName().equals("wf_var_reference")) {
                    referenceVariables.add(f.getFurniId());
                }
            }
            Map<String, Integer> missing = AvailabilityChecker.missingItems(fakeDropInfo, extension.getInventory(), furniData);
            if (missing == null) {
                extension.sendVisualChatInfo("ERROR: Inventory, catalog or furnidata is unavailable");
            }
            else {
                if (!missing.isEmpty()) {
                    if (extension.allowIncompleteBuilds()) {
                        extension.sendVisualChatInfo("Some items were not available, building anyways..");
                    }
                    else {
                        extension.sendVisualChatInfo("ERROR: Some items were not available, check the availability first!");
                        return;
                    }
                }
                collectStackTiles(furniData);

                state = BuildingImportState.AWAITING_UNOCCUPIED_SPACE;
                extension.sendVisualChatInfo("Select unoccupied space in the room");
            }

        }
        else {
            extension.sendVisualChatInfo("ERROR: No preset selected!");
        }
    }

    private void collectStackTiles(FurniDataTools furniData) {
        mainStackTile = extension.stackTile().getId();

        allAvailableStackTiles = new ArrayList<>();
        Set<String> allStacktileClasses = Arrays.stream(StackTileSetting.values()).map(StackTileSetting::getClassName).collect(Collectors.toSet());
        allStacktileClasses.forEach(c -> {
            List<HFloorItem> stackTiles = new ArrayList<>(extension.getFloorState().getItemsFromType(furniData, c));
            stackTiles.removeIf(t -> extension.untouchable().contains(t.getId()));
            if (!stackTiles.isEmpty()) {
                HFloorItem stackTile = stackTiles.getFirst();
                allAvailableStackTiles.add(new StackTileInfo(
                        stackTile.getId(),
                        stackTile.getTile(),
                        stackTile.getFacing().ordinal(),
                        StackTileSetting.fromClassName(c).getDimension()
                ));
            }
        });

        // the main tile may be missing from the engine's room data (the host found it elsewhere): move with it too
        HFloorItem main = extension.stackTile();
        if (main != null && allAvailableStackTiles.stream().noneMatch(t -> t.getFurniId() == main.getId())) {
            StackTileSetting s = StackTileSetting.fromClassName(furniData.getFloorItemName(main.getTypeId()));
            if (s != null) allAvailableStackTiles.removeIf(t -> t.getDimension() == s.getDimension());
            allAvailableStackTiles.add(new StackTileInfo(main.getId(), main.getTile(), main.getFacing().ordinal(),
                    s == null ? 1 : s.getDimension()));
        }

        if (!allAvailableStackTiles.isEmpty()) {
            extension.getLogger().log(String.format("Detected %d available types of stacktiles", allAvailableStackTiles.size()), "green");
        }

        mainStackDimensions = extension.getStackTileSetting().getDimension();
    }

    /** Why an import cannot start now, in Portuguese; null when it can. */
    private String notReadyReason() {
        if (extension.getFloorState() == null || !extension.getFloorState().inRoom()) return "Sem dados do quarto: recarregue o quarto.";
        if (!extension.furniDataReady()) return "Ainda carregando os dados dos mobis.";
        if (extension.getInventory() == null || extension.getInventory().getState() != Inventory.InventoryState.LOADED)
            return "Inventário não carregado: abra o inventário uma vez.";
        if (extension.stackTile() == null) return "Nenhuma lajota no quarto.";
        if (extension.getPermissions() == null || !extension.getPermissions().canMoveFurni()) return "Sem direitos neste quarto.";
        if (extension.shouldExportWired() && !extension.getPermissions().canModifyWired()) return "Sem permissão para editar wireds.";
        return null;
    }

    private String missingLines(Map<String, Integer> missing) {
        return missing.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> nameOf(e.getKey()) + " × " + e.getValue()).collect(Collectors.joining(", "));
    }

    /** The name players see (from furnidata), or the class when it has none. */
    private String nameOf(String cls) {
        try {
            FurniDataTools fd = extension.getFurniDataTools();
            furnidata.details.FloorItemDetails d = fd == null || cls == null ? null : fd.getFloorItemDetails(cls);
            if (d != null && d.name != null && !d.name.isBlank()) return d.name.trim();
        } catch (RuntimeException ignored) {}
        return cls;
    }

    /**
     * Imports {@code cfg} without chat steps: furni at {@code root} + their relative spot, stackables dropped at
     * {@code stackSpot}, {@code reserved} kept free for wired that must be saved apart.
     * With {@code absoluteHeights} the heights in the config are the final heights.
     * Returns null when started, or why it cannot start.
     */
    public String start(PresetConfig cfg, HPoint root, HPoint reserved, HPoint stackSpot, PostConfig post,
                        boolean absoluteHeights, ImportListener l) {
        synchronized (lock) {
            if (state != BuildingImportState.NONE) return "Já existe uma importação em andamento.";
            String why = notReadyReason();
            if (why != null) return why;

            PresetConfig working = new PresetConfig(cfg.toJsonObject());
            Map<Integer, Integer> idMap = working.applyPostConfig(post);
            FurniDataTools furniData = extension.getFurniDataTools();
            List<FurniDropInfo> need = new ArrayList<>();
            List<Integer> references = new ArrayList<>();
            for (PresetFurni f : working.getFurniture()) {
                need.add(new FurniDropInfo(-1, -1, furniData.getFloorTypeId(f.getClassName()), post.getItemSource(), -1, ""));
                if (f.getClassName().equals("wf_var_reference")) references.add(f.getFurniId());
            }
            Map<String, Integer> missing = AvailabilityChecker.missingItems(need, extension.getInventory(), furniData);
            if (missing == null) return "Inventário ou furnidata indisponível.";
            if (!missing.isEmpty() && !extension.allowIncompleteBuilds()) return "Faltam mobis: " + missingLines(missing);

            failures.clear();
            placedIds.clear();
            if (!missing.isEmpty()) failures.add("Faltam: " + missingLines(missing));
            workingPresetConfig = working;
            postConfig = post;
            realFurniIdMap = idMap;
            externalIds = cfg.getExternalIds().stream().filter(e -> extension.getFloorState().furniFromId(e) != null)
                    .collect(Collectors.toSet());
            expectFurniDrops = new HashMap<>();
            inventoryCache.clear();
            referenceVariables = references;
            collectStackTiles(furniData);
            reservedSpace = reserved;
            rootLocation = root;
            fixedStackSpot = stackSpot;
            heightOffset = absoluteHeights ? 0 : PresetUtils.lowestFloorPoint(extension.getFloorState(), workingPresetConfig, rootLocation);
            listener = l;
            dropsDone = 0;
            wiredsSaved = 0;
            totalDrops = working.getFurniture().size();
            reported.set(false);
            state = BuildingImportState.ADD_UNSTACKABLES;
        }
        new Thread(() -> {
            try {
                addUnstackables();
            } catch (RuntimeException e) {
                failures.add("Erro: " + e);
                state = BuildingImportState.NONE;
            } finally {
                report();
            }
        }, "gpresets-import").start();
        return null;
    }

    /** Stops the running import: nothing more is sent. */
    public void stop() {
        synchronized (lock) {
            state = BuildingImportState.NONE;
        }
    }

    private void detail(String line) {
        ImportListener l = listener;
        if (l != null) l.detail(line);
    }

    /** Puts the stack tile on (x, y) at {@code hundredths}: furni dropped on it all land at that height. */
    private void placeStackTile(int x, int y, int hundredths) {
        moveFurni(mainStackTile, x, y, 0, false, -1);
        extension.sendToServer(new HPacket("SetCustomStackingHeight", HMessage.Direction.TOSERVER, mainStackTile, hundredths));
        Utils.sleep(40);
        detail(String.format("Lajota posta no quadrado %d,%d (altura %.2f)", x, y, hundredths / 100.0));
    }

    private void progress(String stage, int done, int total) {
        ImportListener l = listener;
        if (l != null) l.progress(stage, done, total);
    }

    private void report() {
        ImportListener l = listener;
        if (l != null && reported.compareAndSet(false, true)) {
            l.finished(new ImportReport(placedIds.size(), wiredsSaved, failures, placedIds));
        }
        listener = null;
        fixedStackSpot = null;
    }

    private void moveAvatar(HMessage hMessage) {
        synchronized (lock) {
            boolean startAddingFurni = false;

            if (state == BuildingImportState.AWAITING_UNOCCUPIED_SPACE) {
                hMessage.setBlocked(true);
                reservedSpace = new HPoint(
                        hMessage.getPacket().readInteger(),
                        hMessage.getPacket().readInteger()
                );

                if (rootLocation == null) {
                    state = BuildingImportState.AWAITING_ROOT_LOCATION;
                    extension.sendVisualChatInfo("Select where the preset should be imported");
                }
                else {
                    startAddingFurni = true;
                }
            }
            else if (state == BuildingImportState.AWAITING_ROOT_LOCATION) {
                hMessage.setBlocked(true);
                int x = hMessage.getPacket().readInteger();
                int y = hMessage.getPacket().readInteger();
                rootLocation = new HPoint(
                        x,
                        y//,
//                        PresetUtils.lowestFloorPoint(extension.getFloorState(), workingPresetConfig, new HPoint(x, y))
                );

                startAddingFurni = true;
            }

            if (startAddingFurni) {
                heightOffset = PresetUtils.lowestFloorPoint(extension.getFloorState(), workingPresetConfig, rootLocation);

                state = BuildingImportState.ADD_UNSTACKABLES;
                new Thread(this::addUnstackables).start();
                extension.sendVisualChatInfo("Adding furniture...");
            }
        }
    }

    Map<Integer, LinkedList<HInventoryItem>> inventoryCache = new HashMap<>();

    private void dropFurni(FurniDropInfo dropInfo) {
        FurniDataTools furniData = extension.getFurniDataTools();

        int typeId = dropInfo.getTypeId();
        String className = furniData.getFloorItemName(typeId);

        ItemSource source = dropInfo.getItemSource();

        Inventory inventory = extension.getInventory();

        int offerId = furniData.getFloorItemDetails(className).bcOfferId;
        if (!inventoryCache.containsKey(typeId)) {
            inventoryCache.put(typeId, new LinkedList<>(inventory.getFloorItemsByType(typeId)));
        }
        LinkedList<HInventoryItem> inventoryItems = inventoryCache.get(typeId);

        boolean useBC = source == ItemSource.ONLY_BC || (source == ItemSource.PREFER_BC && offerId != -1)
                || ( source == ItemSource.PREFER_INVENTORY && inventoryItems.isEmpty());

        if (useBC) {
            if (offerId == -1) {
                if (!extension.allowIncompleteBuilds()) {
                    state = BuildingImportState.NONE;
                    extension.sendVisualChatInfo("Parado: " + nameOf(className) + " não está no CA.");
                    failures.add("Não está no CA: " + nameOf(className));
                }
                else {
                    extension.sendVisualChatInfo(nameOf(className) + " não está no CA; seguindo sem ele.");
                    failures.add("Não está no CA: " + nameOf(className));
                }
                return;
            }
            extension.sendToServer(new HPacket(
                    "BuildersClubPlaceRoomItem",
                    HMessage.Direction.TOSERVER,
                    -1,
                    offerId,
                    dropInfo.getExtraParam(),
                    dropInfo.getX(),
                    dropInfo.getY(),
                    dropInfo.getRotation(),
                    true
            ));

            Utils.sleep(230);
        }
        else {
            if (inventoryItems.isEmpty()) {
                if (!extension.allowIncompleteBuilds()) {
                    state = BuildingImportState.NONE;
                    extension.sendVisualChatInfo("Parado: " + nameOf(className) + " não está no inventário.");
                    failures.add("Não está no inventário: " + nameOf(className));
                }
                else {
                    extension.sendVisualChatInfo(nameOf(className) + " não está no inventário; seguindo sem ele.");
                    failures.add("Não está no inventário: " + nameOf(className));
                }
                return;
            }
            HInventoryItem item = inventoryItems.pollFirst();
            extension.sendToServer(new HPacket(
                    "PlaceObject",
                    HMessage.Direction.TOSERVER,
                    String.format("-%d %d %d %d",
                            item.getId(),
                            dropInfo.getX(),
                            dropInfo.getY(),
                            dropInfo.getRotation()
                    )
            ));

//            Utils.sleep(600);
            Utils.sleep(150);
        }
    }

    /** Squares a furni covers ({w, h}), with its rotation: furnidata's x and y swap when it faces 2 or 6. */
    static int[] footprint(FurniDataTools furniData, String className, int rotation) {
        furnidata.details.FloorItemDetails d = furniData == null ? null : furniData.getFloorItemDetails(className);
        int w = d == null ? 1 : Math.max(1, d.xDim), h = d == null ? 1 : Math.max(1, d.yDim);
        int r = Math.floorMod(rotation, 8);
        return r == 2 || r == 6 ? new int[]{h, w} : new int[]{w, h};
    }

    /** {w, h} of the biggest stack tile in the room ({1, 2} for the 1x2 one). */
    private int[] biggestStackTile() {
        int best = 1;
        boolean oneByTwo = false;
        if (allAvailableStackTiles != null)
            for (StackTileInfo t : allAvailableStackTiles) {
                if (t.getDimension() == -1) oneByTwo = true;
                else best = Math.max(best, t.getDimension());
            }
        return best == 1 && oneByTwo ? new int[]{1, 2} : new int[]{best, best};
    }

    private void moveFurni(int furniId, int x, int y, int rot, boolean moveStackTile, double height) {
        moveFurni(furniId, x, y, rot, moveStackTile, height, 1, 1);
    }

    /** {@code w} x {@code h}: the squares the furni covers, so the stack tile can lie under all of them. */
    private void moveFurni(int furniId, int x, int y, int rot, boolean moveStackTile, double height, int w, int h) {
        if (moveStackTile) {
            StackTileInfo stackInfo = StackTileUtils.findBestDropLocation(x, y, w, h, allAvailableStackTiles, extension.getFloorState(), reservedSpace);
            if (stackInfo != null) {
                moveFurni(stackInfo.getFurniId(), stackInfo.getLocation().getX(), stackInfo.getLocation().getY(),
                        stackInfo.getRotation(), false, -1);
                if (height != -1) {
                    extension.sendToServer(new HPacket(
                            "SetCustomStackingHeight",
                            HMessage.Direction.TOSERVER,
                            stackInfo.getFurniId(),
                            ((int) (height * 100)) + heightOffset * 100
                    ));

                    Utils.sleep(40);
                }
            }
        }

        extension.sendToServer(new HPacket(
                "MoveObject",
                HMessage.Direction.TOSERVER,
                furniId,
                x, y, rot
        ));

        Utils.sleep(60);
    }

    private void attemptSetState(int furniId, String targetState) {
        FloorState floor = extension.getFloorState();
        FurniDataTools furniData = extension.getFurniDataTools();
        if (floor == null || furniData == null || floor.furniFromId(furniId) == null) return;

        HFloorItem item = floor.furniFromId(furniId);
        detail("   ↳ deixando " + nameOf(furniData.getFloorItemName(item.getTypeId())) + " no estado " + targetState);
        boolean isStackable = furniData.isStackable(furniData.getFloorItemName(item.getTypeId()));
        HPoint originalLocation = item.getTile();
        int originalRotation = item.getFacing().ordinal();

        if (extension.getPermissions().canModifyWired()) {
            // Set state using the @state variable
            extension.sendToServer(new HPacket("WiredSetObjectVariableValue", HMessage.Direction.TOSERVER, 0, furniId, "-110", Integer.parseInt(targetState)));
            Utils.sleep(Math.max(extension.getSafeFeedbackTimeout(), 60));
        } else {
            String currentState = StateExtractor.stateFromItem(item);
            if (currentState == null || currentState.equals(targetState)) {
                return;
            }

            synchronized (lock) {
                if (state != BuildingImportState.NONE) {
                    moveFurni(furniId, reservedSpace.getX(), reservedSpace.getY(), 0, false, -1);
                }
            }

            String newState = "-1";

            int i = 0;
            while (state != BuildingImportState.NONE && newState != null && !currentState.equals(newState) && !newState.equals(targetState) && i < 20) {
                currentState = newState;

                extension.sendToServer(new HPacket("UseFurniture", HMessage.Direction.TOSERVER, furniId, 0));
                Utils.sleep(Math.max(extension.getSafeFeedbackTimeout(), 60));

                HFloorItem itemNew = floor.furniFromId(furniId);
                newState = StateExtractor.stateFromItem(itemNew);

                i++;
            }
        }

        moveFurni(furniId, originalLocation.getX(), originalLocation.getY(), originalRotation, isStackable, -1);
    }


    private long latestConditionSave = -1;
    private long latestTriggerSave = -1;
    private long latestEffectSave = -1;
    private long latestAddonSave = -1;
    private long latestSelectorSave = -1;
    private long latestVariableSave = -1;

    private final Semaphore wiredSaveConfirmation = new Semaphore(0);
    private final Semaphore wiredVariableConfirmation = new Semaphore(0);

    private void wiredSaved(HMessage hMessage) {
        if (state == BuildingImportState.SETUP_WIRED) {
            wiredSaveConfirmation.release();
        }
    }

    /**
     * The variables a wired needs that the room has not given yet ("s7-2" means variable 7). The list stays
     * changeable: the variables packet removes from it while the wired waits, and the next wired replaces it.
     */
    static List<String> variablesToWaitFor(List<String> wanted, Set<String> known) {
        List<String> out = new java.util.concurrent.CopyOnWriteArrayList<>();
        for (String id : wanted) {
            String v = id.startsWith("s") ? id.substring(1).split("-")[0] : id;
            if (!known.contains(v)) out.add(v);
        }
        return out;
    }

    private void saveWired(PresetWiredBase presetWired, int attempt) {
        if (attempt > 2) {
            detail("   ↳ não salvou depois de 3 tentativas");
            failures.add("Um wired não salvou (id " + presetWired.getWiredId() + " no preset).");
            return;
        }

        long latestSave = 0;

        if (presetWired instanceof PresetWiredCondition) latestSave = latestConditionSave;
        else if (presetWired instanceof PresetWiredEffect) latestSave = latestEffectSave;
        else if (presetWired instanceof PresetWiredTrigger) latestSave = latestTriggerSave;
        else if (presetWired instanceof PresetWiredAddon) latestSave = latestAddonSave;
        else if (presetWired instanceof PresetWiredSelector) latestSave = latestSelectorSave;
        else if (presetWired instanceof PresetWiredVariable) latestSave = latestVariableSave;

        int delay = 300 - ((int)(Math.min(300, System.currentTimeMillis() - latestSave)));
        if (delay > 0) Utils.sleep(delay);

        wiredSaveConfirmation.drainPermits();
        wiredVariableConfirmation.drainPermits();

        if (presetWired.getVariableIds() != null && !presetWired.getVariableIds().isEmpty()) {
            needVariableIds = variablesToWaitFor(presetWired.getVariableIds(), realVariableIdMap.keySet());
            if(!needVariableIds.isEmpty()) {
                extension.sendToServer(new HPacket("WiredGetAllVariablesDiffs", HMessage.Direction.TOSERVER, 0));
                boolean gotVariableConfirmation = false;
                try { gotVariableConfirmation = wiredVariableConfirmation.tryAcquire(5, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {}
                if (!gotVariableConfirmation)
                    detail("   ↳ a variável não existe neste quarto: o wired fica sem ela");
            }
        }

        PresetWiredBase presetWiredBase;
        synchronized (lock) {
            if (referenceVariables.contains(presetWired.getWiredId())) {
                String defaultId = presetWired.getVariableIds().getFirst();
                realVariableIdMap.put(defaultId, defaultId);
            }
            Map<Integer, Integer> ids = realFurniIdMap;
            if (!externalIds.isEmpty()) { // room furni outside the preset keep their own id
                ids = new HashMap<>(realFurniIdMap);
                for (int e : externalIds) ids.putIfAbsent(e, e);
            }
            presetWiredBase = presetWired.applyWiredConfig(extension.ext(), ids, realVariableIdMap);
        }

        if (presetWired instanceof PresetWiredCondition) latestConditionSave = System.currentTimeMillis();
        else if (presetWired instanceof PresetWiredEffect) latestEffectSave = System.currentTimeMillis();
        else if (presetWired instanceof PresetWiredTrigger) latestTriggerSave = System.currentTimeMillis();
        else if (presetWired instanceof PresetWiredAddon) latestAddonSave = System.currentTimeMillis();
        else if (presetWired instanceof PresetWiredSelector) latestSelectorSave = System.currentTimeMillis();
        else if (presetWired instanceof PresetWiredVariable) latestVariableSave = System.currentTimeMillis();

        boolean gotConfirmation = false;
        try { gotConfirmation = wiredSaveConfirmation.tryAcquire(5, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {}

        if (presetWired instanceof PresetWiredVariable) {
            variablesProcessed++;
            
            if(variablesProcessed >= variablesToProcess) {
                extension.sendToServer(new HPacket("WiredGetAllVariablesDiffs", HMessage.Direction.TOSERVER, 0));
                boolean gotVariableConfirmation = false;
                try { gotVariableConfirmation = wiredVariableConfirmation.tryAcquire(5, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {}
            }
        }

        if (gotConfirmation) {
            if (presetWiredBase != null) {
                extension.getExporter().cacheWiredConfig(presetWiredBase);
            }
        }
        else if (state != BuildingImportState.NONE) {   // stopped: no retry
            detail("   ↳ o jogo não respondeu, tentando de novo");
            saveWired(presetWired, attempt + 1);
        }
    }

    /**
     * The order G-Presets moves furni into place: the preset's own order, with every trigger after everything
     * else, so no wired stack comes alive before all of its effects, conditions and extras are in place.
     */
    static List<PresetFurni> gPresetsOrder(List<PresetFurni> furni) {
        List<PresetFurni> out = new ArrayList<>();
        for (PresetFurni f : furni) if (!isTrigger(f)) out.add(f);
        for (PresetFurni f : furni) if (isTrigger(f)) out.add(f);
        return out;
    }

    private static boolean isTrigger(PresetFurni f) { return f.getClassName().startsWith("wf_trg_"); }

    /**
     * {@link #gPresetsOrder}, except that a furni wider than the stack tile goes before anything at its height or
     * higher on its other squares: those squares are not under the tile, so whatever already stands there would lift
     * it into the air. {@code dims} gives the squares a furni covers ({w, h}, rotation applied); {@code tile} is the
     * biggest stack tile's {w, h}.
     */
    static List<PresetFurni> moveOrder(List<PresetFurni> furni, java.util.function.Function<PresetFurni, int[]> dims, int[] tile) {
        List<PresetFurni> order = gPresetsOrder(furni);
        int n = order.size();
        int[][] box = new int[n][];
        for (int i = 0; i < n; i++) {
            PresetFurni f = order.get(i);
            int[] d = dims.apply(f);
            box[i] = new int[]{f.getLocation().getX(), f.getLocation().getY(), Math.max(1, d[0]), Math.max(1, d[1])};
        }
        List<Set<Integer>> after = new ArrayList<>();     // after.get(i): furni that must go after i
        for (int i = 0; i < n; i++) after.add(new HashSet<>());
        for (int p = 0; p < n; p++) {
            int w = box[p][2], h = box[p][3];
            boolean coveredByTile = (tile[0] >= w && tile[1] >= h) || (tile[0] >= h && tile[1] >= w);
            if (coveredByTile) continue;
            double pz = order.get(p).getLocation().getZ();
            for (int q = 0; q < n; q++) {
                if (q == p || order.get(q).getLocation().getZ() < pz - 1e-6) continue;
                if (touchesOffRoot(box[p], box[q])) after.get(p).add(q);
            }
        }
        for (int p = 0; p < n; p++)                       // both ways: the bigger furni first, else the stack order
            for (int q : new ArrayList<>(after.get(p)))
                if (q > p && after.get(q).contains(p)) {
                    boolean pFirst = box[p][2] * box[p][3] >= box[q][2] * box[q][3];
                    if (pFirst) after.get(q).remove(p); else after.get(p).remove(q);
                }

        int[] waiting = new int[n];
        for (int p = 0; p < n; p++) for (int q : after.get(p)) waiting[q]++;
        PriorityQueue<Integer> ready = new PriorityQueue<>();
        for (int i = 0; i < n; i++) if (waiting[i] == 0) ready.add(i);
        boolean[] done = new boolean[n];
        List<PresetFurni> out = new ArrayList<>(n);
        while (out.size() < n) {
            while (!ready.isEmpty() && done[ready.peek()]) ready.poll();
            int next;
            int firstLeft = 0;
            while (done[firstLeft]) firstLeft++;
            boolean onlyTriggersReady = ready.isEmpty() || isTrigger(order.get(ready.peek()));
            if (onlyTriggersReady && !isTrigger(order.get(firstLeft))) next = firstLeft; // triggers stay last
            else if (!ready.isEmpty()) next = ready.poll();
            else next = firstLeft;                         // a loop: take the first left in order
            if (done[next]) continue;
            done[next] = true;
            out.add(order.get(next));
            for (int q : after.get(next)) if (!done[q] && --waiting[q] == 0) ready.add(q);
        }
        return out;
    }

    /** Whether furni b covers any square of furni a other than a's own root square (x, y, w, h boxes). */
    private static boolean touchesOffRoot(int[] a, int[] b) {
        for (int x = a[0]; x < a[0] + a[2]; x++)
            for (int y = a[1]; y < a[1] + a[3]; y++) {
                if (x == a[0] && y == a[1]) continue;
                if (x >= b[0] && x < b[0] + b[2] && y >= b[1] && y < b[1] + b[3]) return true;
            }
        return false;
    }

    private void moveFurniture() {
        FurniDataTools furniData = extension.getFurniDataTools();

        List<PresetFurni> moveList;

        synchronized (lock) {
            List<PresetFurni> toMove = new ArrayList<>();
            workingPresetConfig.getFurniture().forEach(p -> {
                if (furniData.isStackable(p.getClassName()) && realFurniIdMap.containsKey(p.getFurniId())) {
                    toMove.add(p);
                }
            });
            moveList = moveOrder(toMove, p -> footprint(furniData, p.getClassName(), p.getRotation()), biggestStackTile());
        }

        Map<Integer, PresetFurni> movesByRealId = new HashMap<>();

        int i = 0;
        while (state == BuildingImportState.MOVE_FURNITURE && i < moveList.size()) {
            PresetFurni moveFurni = moveList.get(i);
            i++;
            int realFurniId = realFurniIdMap.get(moveFurni.getFurniId());

            if (moveFurni.getState() != null) {
                attemptSetState(realFurniId, moveFurni.getState());
            }

            movesByRealId.put(realFurniId, moveFurni);
            detail(String.format("Levando %s para %d,%d, altura %.2f — %d de %d", nameOf(moveFurni.getClassName()),
                    moveFurni.getLocation().getX() + rootLocation.getX(), moveFurni.getLocation().getY() + rootLocation.getY(),
                    moveFurni.getLocation().getZ(), i, moveList.size()));
            progress("Movendo", i, moveList.size());
            int[] size = footprint(furniData, moveFurni.getClassName(), moveFurni.getRotation());
            moveFurni(
                    realFurniId,
                    moveFurni.getLocation().getX() + rootLocation.getX(),
                    moveFurni.getLocation().getY() + rootLocation.getY(),
                    moveFurni.getRotation(),
                    true,
                    moveFurni.getLocation().getZ(),// + rootLocation.getZ()
                    size[0], size[1]
            );
        }


        // second pass
        Utils.sleep(300 + extension.getSafeFeedbackTimeout());
        if (state == BuildingImportState.MOVE_FURNITURE) {
            // fix: the stack spot was listed twice, so its furni were moved twice
            List<HFloorItem> maybeNotMovedItems = extension.getFloorState().getFurniOnTile(stackTileLocation.getX(), stackTileLocation.getY());
            maybeNotMovedItems.addAll(extension.getFloorState().getFurniOnTile(reservedSpace.getX(), reservedSpace.getY()));
            maybeNotMovedItems = maybeNotMovedItems.stream().filter(h -> {
                PresetFurni p = movesByRealId.get(h.getId());
                if (p == null) return false;
                return p.getLocation().getX() + rootLocation.getX() != h.getTile().getX() ||
                        p.getLocation().getY() + rootLocation.getY() != h.getTile().getY() ||
                        p.getRotation() != h.getFacing().ordinal();
            }).collect(Collectors.toList());

            for (HFloorItem o : maybeNotMovedItems) {
                if (state != BuildingImportState.MOVE_FURNITURE) break;

                PresetFurni p = movesByRealId.get(o.getId());
                int[] size = footprint(furniData, p.getClassName(), p.getRotation());

                moveFurni(
                        o.getId(),
                        p.getLocation().getX() + rootLocation.getX(),
                        p.getLocation().getY() + rootLocation.getY(),
                        p.getRotation(),
                        true,
                        p.getLocation().getZ(),// + rootLocation.getZ()
                        size[0], size[1]
                );
            }
        }

        if (state == BuildingImportState.MOVE_FURNITURE) {
            for(StackTileInfo stackTileInfo : allAvailableStackTiles) {
                moveFurni(stackTileInfo.getFurniId(), stackTileInfo.getLocation().getX(), stackTileInfo.getLocation().getY(),
                        stackTileInfo.getRotation(), false, -1);
            }

        }

        synchronized (lock) {
            if (state == BuildingImportState.MOVE_FURNITURE) {
                state = BuildingImportState.NONE;
                extension.sendVisualChatInfo("Preset montado.");
                extension.getLogger().log("Finished importing the preset!", "green");
            }
        }
    }

    private void setupWired() {
        List<PresetWiredBase> allWireds = new ArrayList<>();
        Map<Integer, List<PresetWiredFurniBinding>> wiredBindings = new HashMap<>();
        Map<Integer, PresetFurni> furni = new HashMap<>();

        synchronized (lock) {
            PresetWireds presetWireds = workingPresetConfig.getPresetWireds();

            int maxSize = Math.max(presetWireds.getConditions().size(),
                    Math.max(presetWireds.getEffects().size(),
                            Math.max(presetWireds.getTriggers().size(),
                                    Math.max(presetWireds.getAddons().size(),
                                            Math.max(presetWireds.getSelectors().size(),
                                                presetWireds.getVariables().size()
                                            )
                                    )
                            )
                    )
            );

            Predicate<PresetWiredBase> filter = (wiredBase) -> realFurniIdMap.containsKey(wiredBase.getWiredId());
            Predicate<PresetWiredBase> isDependantOnVars = (wiredBase) -> !wiredBase.getVariableIds().isEmpty();

            allWireds.addAll(
                    presetWireds.getVariables().stream()
                            .filter(filter)
                            .filter(isDependantOnVars.negate())
                            .toList()
            );
            variablesProcessed = 0;
            variablesToProcess = allWireds.size();
            allWireds.addAll(
                    presetWireds.getAddons().stream()
                            .filter(filter)
                            .filter(isDependantOnVars.negate())
                            .toList()
            );
            allWireds.addAll(
                    presetWireds.getVariables().stream()
                            .filter(filter)
                            .filter(isDependantOnVars)
                            .toList()
            );
            allWireds.addAll(
                    presetWireds.getAddons().stream()
                            .filter(filter)
                            .filter(isDependantOnVars)
                            .toList()
            );
            allWireds.addAll(presetWireds.getConditions().stream().filter(filter).toList());
            allWireds.addAll(presetWireds.getEffects().stream().filter(filter).toList());
            allWireds.addAll(presetWireds.getTriggers().stream().filter(filter).toList());
            allWireds.addAll(presetWireds.getSelectors().stream().filter(filter).toList());

            workingPresetConfig.getBindings().forEach(b -> {
                if (!wiredBindings.containsKey(b.getWiredId())) wiredBindings.put(b.getWiredId(), new ArrayList<>());
                wiredBindings.get(b.getWiredId()).add(b);
            });
            workingPresetConfig.getFurniture().forEach(p -> furni.put(p.getFurniId(), p));
        }
        
        int i = 0;
        while (state == BuildingImportState.SETUP_WIRED && i < allWireds.size()) {
            PresetWiredBase wiredBase = allWireds.get(i);

            if ((i + 1) % 50 == 0) {
                extension.getLogger().log(String.format("Setting up wired.. (%d/%d)", i+1, allWireds.size()), "orange");
            }

            i++;

            FloorState floor = extension.getFloorState();
            FurniDataTools furniData = extension.getFurniDataTools();

            List<PresetWiredFurniBinding> bindings = wiredBindings.get(wiredBase.getWiredId());

            List<FurniMoveInfo> bindMoves = new ArrayList<>();
            List<FurniMoveInfo> undoBindMoves = new ArrayList<>();

            if (bindings != null) {
                // set stuff to the right rotation/location/state
                for (PresetWiredFurniBinding binding : bindings) {
                    int furniId;
                    synchronized (lock) {
                        if (state != BuildingImportState.SETUP_WIRED) return;

                        if (!realFurniIdMap.containsKey(binding.getFurniId())) continue;
                        furniId = realFurniIdMap.get(binding.getFurniId());
                    }
                    if (binding.getState() != null) {
                        String targetState = binding.getState();
                        attemptSetState(furniId, targetState);
                    }
                    synchronized (lock) {
                        if (state != BuildingImportState.SETUP_WIRED) return;

                        boolean needMovement = binding.getLocation() != null || binding.getRotation() != null || binding.getAltitude() != null;
                        if (needMovement) {
                            HFloorItem floorItem = floor.furniFromId(furniId);
                            if (floorItem != null) {
                                boolean needStacktile =
                                        furniData.isStackable(furniData.getFloorItemName(extension.getFloorState().furniFromId(furniId).getTypeId()))
                                        || binding.getAltitude() != null;

                                FurniMoveInfo undoMovement = new FurniMoveInfo(
                                        furniId, floorItem.getTile().getX(), floorItem.getTile().getY(),
                                        floorItem.getFacing().ordinal(), null, needStacktile);
                                undoBindMoves.add(undoMovement);

                                // fix: without a location the target is the furni's own new tile (it was its current tile + root again)
                                PresetFurni own = furni.get(binding.getFurniId());
                                int targetX = own != null ? own.getLocation().getX() + rootLocation.getX() : floorItem.getTile().getX();
                                int targetY = own != null ? own.getLocation().getY() + rootLocation.getY() : floorItem.getTile().getY();
                                int targetRotation = floorItem.getFacing().ordinal();
                                Integer targetAltitude = null;

                                if (binding.getLocation() != null) {
                                    targetX = binding.getLocation().getX() + rootLocation.getX();
                                    targetY = binding.getLocation().getY() + rootLocation.getY();
                                }
                                if (binding.getRotation() != null) {
                                    targetRotation = binding.getRotation();
                                }
                                if (binding.getAltitude() != null) {
                                    targetAltitude = binding.getAltitude();
                                }

                                FurniMoveInfo movement = new FurniMoveInfo(
                                        furniId, targetX, targetY, targetRotation, targetAltitude, needStacktile);
                                bindMoves.add(movement);
                            }
                        }
                    }


                }
            }

            for (FurniMoveInfo furniMoveInfo : bindMoves) {
                if (state != BuildingImportState.SETUP_WIRED) return;           // Parar: stop at the next step
                double altitude = furniMoveInfo.getAltitude() == null ? -1 : ((double) furniMoveInfo.getAltitude()) / 100;
                moveFurni(
                        furniMoveInfo.getFurniId(), furniMoveInfo.getX(), furniMoveInfo.getY(),
                        furniMoveInfo.getRotation(), furniMoveInfo.useStackTile(), altitude
                );
            }

            if (state != BuildingImportState.SETUP_WIRED) return;
            PresetFurni wiredFurni = furni.get(wiredBase.getWiredId());
            boolean holdsPlaceholderOrCapturer = Arrays.asList(
                    "wf_xtra_text_output_variable",
                    "wf_xtra_text_output_username",
                    "wf_xtra_text_output_furni_name",
                    "wf_xtra_text_input_variable",
                    "wf_trg_receive_dataframe"
                ).contains(wiredFurni.getClassName());

            int realId = realFurniIdMap.get(wiredBase.getWiredId());
            HPoint location = floor.furniFromId(realId).getTile();

            if (holdsPlaceholderOrCapturer) {
                moveFurni(realId, reservedSpace.getX(), reservedSpace.getY(), 0, true, -1);
            }

            detail(String.format("Configurando %s — %d de %d%s", nameOf(wiredFurni.getClassName()), i, allWireds.size(),
                    bindMoves.isEmpty() ? "" : " (ajusta " + bindMoves.size() + (bindMoves.size() == 1 ? " mobi)" : " mobis)")));
            saveWired(wiredBase, 0);
            wiredsSaved++;
            progress("Configurando wireds", i, allWireds.size());

            if (holdsPlaceholderOrCapturer) {
                moveFurni(realId, location.getX(), location.getY(), wiredFurni.getRotation(), true, -1);
            }

            for (FurniMoveInfo furniMoveInfo : undoBindMoves) {
                double altitude = furniMoveInfo.getAltitude() == null ? -1 : ((double) furniMoveInfo.getAltitude()) / 100;
                moveFurni(
                        furniMoveInfo.getFurniId(), furniMoveInfo.getX(), furniMoveInfo.getY(),
                        furniMoveInfo.getRotation(), furniMoveInfo.useStackTile(), altitude
                );
                // todo maybe set to original height? perhaps needed when furni is overridden with existing furni
            }
        }


        synchronized (lock) {
            if (state == BuildingImportState.SETUP_WIRED) {
                state = BuildingImportState.MOVE_FURNITURE;
            }
        }
        if (state == BuildingImportState.MOVE_FURNITURE) {
            extension.sendVisualChatInfo("Levando os mobis para o lugar...");
            moveFurniture();
        }
    }

    private void dropAllOtherFurni() {
        FurniDataTools furniData = extension.getFurniDataTools();
        List<FurniDropInfo> furniDropInfos = new ArrayList<>();

        // everything lands on the stack tile at the floor's height, side by side instead of piled up; triggers
        // get the next square, so they do not join the effects into a live wired stack while it is set up
        int base = (int) Math.round(extension.getFloorState().getTileHeight(stackTileLocation.getX(), stackTileLocation.getY()) * 100);
        placeStackTile(stackTileLocation.getX(), stackTileLocation.getY(), base);

        List<PresetFurni> order = new ArrayList<>();
        synchronized (lock) {
            workingPresetConfig.getFurniture().forEach(f -> { if (!f.getClassName().startsWith("wf_trg_")) order.add(f); });
            workingPresetConfig.getFurniture().forEach(f -> { if (f.getClassName().startsWith("wf_trg_")) order.add(f); });
            order.forEach(f -> {
                if (furniData.isStackable(f.getClassName())) {
                    FurniDropInfo dropInfo = new FurniDropInfo(
                            f.getClassName().startsWith("wf_trg_") ?
                                    stackTileLocation.getX() + 1 :
                                    stackTileLocation.getX(),
                            stackTileLocation.getY(),
                            furniData.getFloorTypeId(f.getClassName()),
                            postConfig.getItemSource(),
                            0,
                            f.getClassName().contains("recolorable") ?
                                    workingPresetConfig.getRecolorables().stream()
                                            .filter(r -> r.getFurniId() == f.getFurniId())
                                            .map(PresetRecolorable::toColorString)
                                            .findFirst()
                                            .orElse("") :
                                    ""
                            );
                    furniDropInfos.add(dropInfo);

                    String key = String.format("%d|%d|%d", dropInfo.getX(), dropInfo.getY(), dropInfo.getTypeId());
                    if (!expectFurniDrops.containsKey(key))
                        expectFurniDrops.put(key, new LinkedList<>());
                    expectFurniDrops.get(key).add(f.getFurniId());
                }
            });
        }

        int i = 0;
        boolean triggerSquare = false;
        while (i < furniDropInfos.size() && state == BuildingImportState.ADD_FURNITURE) {
            FurniDropInfo dropInfo = furniDropInfos.get(i);

            if (!triggerSquare && dropInfo.getX() != stackTileLocation.getX()) {
                triggerSquare = true;
                if (mainStackDimensions < 2) placeStackTile(dropInfo.getX(), dropInfo.getY(), base);
            }
            detail(String.format("Colocando %s — %d de %d", nameOf(furniData.getFloorItemName(dropInfo.getTypeId())), dropsDone + 1, totalDrops));
            dropFurni(dropInfo);
            i++;
            progress("Colocando", ++dropsDone, totalDrops);
        }

        if (state == BuildingImportState.ADD_FURNITURE) {
            int j = 0;
            boolean done;
            do {
                Utils.sleep(500);
                synchronized (lock) {
                    done = state != BuildingImportState.ADD_FURNITURE || expectFurniDrops.isEmpty() || j++ > 7;
                }
            } while (!done);

            synchronized (lock) {
                if (state == BuildingImportState.ADD_FURNITURE) {
                    if (expectFurniDrops.isEmpty() || extension.allowIncompleteBuilds()) {
                        state = BuildingImportState.SETUP_ADS;
                    }
                    else {
                        state = BuildingImportState.NONE;
                        extension.sendVisualChatInfo("Parado: nem todos os mobis chegaram no quarto.");
                        failures.add("Nem todos os mobis chegaram no quarto.");
                                            }
                }
            }
            if (state == BuildingImportState.SETUP_ADS) {
                setupAds();
            }
        }
    }

    private void setupAds() {
        List<PresetAdsBackground> adsBackgrounds = workingPresetConfig.getAdsBackgrounds();
        if (!adsBackgrounds.isEmpty()) {
            extension.sendVisualChatInfo("Configurando os fundos de anúncio...");

            int index = 0;
            while (index < adsBackgrounds.size() && state == BuildingImportState.SETUP_ADS) {
                PresetAdsBackground adsBackground = adsBackgrounds.get(index);

                synchronized (lock) {
                    if (state == BuildingImportState.SETUP_ADS && realFurniIdMap.containsKey(adsBackground.getFurniId())) {
                        int realFurni = realFurniIdMap.get(adsBackground.getFurniId());
                        extension.sendToServer(
                                new HPacket("SetObjectData", HMessage.Direction.TOSERVER,
                                        realFurni, 8,
                                        "imageUrl", adsBackground.getImageUrl(),
                                        "offsetX", adsBackground.getOffsetX(),
                                        "offsetY", adsBackground.getOffsetY(),
                                        "offsetZ", adsBackground.getOffsetZ()
                                )
                        );
                    }
                }

                Utils.sleep(100);
                index++;
            }
        }

        synchronized (lock) {
            if (state == BuildingImportState.SETUP_ADS) {
                state = BuildingImportState.SETUP_WIRED;
            }
        }
        if (state == BuildingImportState.SETUP_WIRED) {
            extension.sendVisualChatInfo("Configurando os wireds...");
            setupWired();
        }
    }

    private boolean locationContainsWired(int x, int y) {
        FloorState floor = extension.getFloorState();
        FurniDataTools furniData = extension.getFurniDataTools();

        return floor.getFurniOnTile(x, y).stream().anyMatch(i -> {
            String className = furniData.getFloorItemName(i.getTypeId());
            return className.startsWith("wf_cnd_") ||
                    className.startsWith("wf_trg_") ||
                    className.startsWith("wf_act_");
        });
    }

    private HPoint findStackTileLocation() {
        // can not be the unoccupied space
        // can also not be a place with wired in the first or second tile (top row)
        // this will be the place where all furniture is placed on
        FloorState floor = extension.getFloorState();


        for (int x = 0; x < 64 - mainStackDimensions; x++) {

            nextIteration:
            for (int y = 0; y < 64 - mainStackDimensions; y++) {

                char reference = floor.floorHeight(x, y);
                if (reference == 'x') continue;

                for (int xOffset = 0; xOffset < mainStackDimensions; xOffset++) {
                    for (int yOffset = 0; yOffset < mainStackDimensions; yOffset++) {
                        if (floor.floorHeight(x + xOffset, y + yOffset) != reference) {
                            continue nextIteration;
                        }
                    }
                }

                if (!locationContainsWired(x, y) && !locationContainsWired(x + 1, y)) {
                    return new HPoint(x, y);
                }
            }
        }
        return new HPoint(0, 0);
    }

    private void addUnstackables() {
        FurniDataTools furniData = extension.getFurniDataTools();
        List<FurniDropInfo> furniDropInfos = new ArrayList<>();

        synchronized (lock) {
            workingPresetConfig.getFurniture().forEach(f -> {
                if (!furniData.isStackable(f.getClassName())) {
                    FurniDropInfo dropInfo = new FurniDropInfo(
                            f.getLocation().getX() + rootLocation.getX(),
                            f.getLocation().getY() + rootLocation.getY(),
                            furniData.getFloorTypeId(f.getClassName()),
                            postConfig.getItemSource(),
                            f.getRotation(),
                            f.getClassName().contains("recolorable") ?
                                    workingPresetConfig.getRecolorables().stream()
                                            .filter(r -> r.getFurniId() == f.getFurniId())
                                            .map(PresetRecolorable::toColorString)
                                            .findFirst()
                                            .orElse("") :
                                    ""
                            );

                    furniDropInfos.add(dropInfo);

                    String key = String.format("%d|%d|%d", dropInfo.getX(), dropInfo.getY(), dropInfo.getTypeId());
                    if (!expectFurniDrops.containsKey(key))
                        expectFurniDrops.put(key, new LinkedList<>());
                    expectFurniDrops.get(key).add(f.getFurniId());
                }
            });
        }

        int i = 0;
        while (i < furniDropInfos.size() && state == BuildingImportState.ADD_UNSTACKABLES) {
            FurniDropInfo dropInfo = furniDropInfos.get(i);
            detail(String.format("Colocando %s no quadrado %d,%d — %d de %d", nameOf(furniData.getFloorItemName(dropInfo.getTypeId())),
                    dropInfo.getX(), dropInfo.getY(), dropsDone + 1, totalDrops));
            dropFurni(dropInfo);

            i++;
            progress("Colocando", ++dropsDone, totalDrops);
        }
//
//        if (state == WiredImportState.ADD_UNSTACKABLES) {
//            if (furniDropInfos.size() > 0) Utils.sleep(2500);
            synchronized (lock) {
                if (state == BuildingImportState.ADD_UNSTACKABLES) {
                    state = BuildingImportState.ADD_FURNITURE;
                }
            }
//        }

        if (state == BuildingImportState.ADD_FURNITURE) {
            HPoint spot = fixedStackSpot;
            stackTileLocation = spot != null ? spot : findStackTileLocation();
            dropAllOtherFurni();
        }

    }

    public void reset() {
        state = BuildingImportState.NONE;
    }

    public void setPresetConfig(PresetConfig presetConfig) {
        this.presetConfig = presetConfig;
    }

    public PresetConfig getPresetConfig() {
        return presetConfig;
    }

    public void setPostConfig(PostConfig postConfig) {
        this.postConfig = postConfig;
    }

//    public PostConfig getPostConfig() {
//        return postConfig;
//    }

    public BuildingImportState getState() {
        return state;
    }
}
