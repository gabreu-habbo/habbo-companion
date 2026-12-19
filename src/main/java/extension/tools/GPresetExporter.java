package extension.tools;

import extension.parsers.HWiredVariable;
import extension.parsers.VariableInternalType;
import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.PresetConfigUtils;
import extension.tools.presetconfig.ads_bg.PresetAdsBackground;
import extension.tools.presetconfig.binding.PresetWiredFurniBinding;
import extension.tools.presetconfig.furni.PresetFurni;
import extension.tools.presetconfig.recolorable.PresetRecolorable;
import extension.tools.presetconfig.wired.*;
import extension.tools.presetconfig.wired.incoming.*;
import furnidata.FurniDataTools;
import game.FloorState;
import gearth.extensions.parsers.HFloorItem;
import gearth.extensions.parsers.HPoint;
import gearth.extensions.parsers.stuffdata.MapStuffData;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;
import utils.StateExtractor;
import utils.Utils;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public class GPresetExporter {

    private final Object lock = new Object();
    private HashMap<String, String> variablesMap = new HashMap<>();
    private boolean hasVariableMap = false;

    public enum PresetExportState {
        NONE,
        AWAITING_RECT1,
        AWAITING_RECT2,
        AWAITING_NAME,
        FETCHING_UNKNOWN_CONFIGS
    }

    private volatile HPoint rectCorner1 = null;
    private volatile HPoint rectCorner2 = null;
    private volatile String exportName = null;
    /** exportIds: the furni to export and where the result goes (null for the rectangle export). */
    private volatile List<Integer> scopeIds = null;
    private volatile boolean scopeKeepOutside = true;
    private volatile Consumer<PresetConfig> idsDone = null;
    private volatile Consumer<String> idsFail = null;

    private volatile PresetExportState state = PresetExportState.NONE;

    private final Map<String, PresetWiredCondition> wiredConditionConfigs = Collections.synchronizedMap(new HashMap<>());
    private final Map<String, PresetWiredEffect> wiredEffectConfigs = Collections.synchronizedMap(new HashMap<>());
    private final Map<String, PresetWiredTrigger> wiredTriggerConfigs = Collections.synchronizedMap(new HashMap<>());
    private final Map<String, PresetWiredAddon> wiredAddonConfigs = Collections.synchronizedMap(new HashMap<>());
    private final Map<String, PresetWiredSelector> wiredSelectorConfigs = Collections.synchronizedMap(new HashMap<>());
    private final Map<String, PresetWiredVariable> wiredVariableConfigs = Collections.synchronizedMap(new HashMap<>());

    private static final Set<String> requireBindings = new HashSet<>(Arrays.asList(
            "wf_act_match_to_sshot", "wf_cnd_match_snapshot", "wf_cnd_not_match_snap", "wf_trg_stuff_state"));
    private final Map<String, List<PresetWiredFurniBinding>> wiredFurniBindings = Collections.synchronizedMap(new HashMap<>());


    private final PresetHost extension;

    public GPresetExporter(PresetHost extension) {
        this.extension = extension;

        extension.intercept(HMessage.Direction.TOSERVER, "UpdateCondition", this::saveCondition);
        extension.intercept(HMessage.Direction.TOSERVER, "UpdateTrigger", this::saveTrigger);
        extension.intercept(HMessage.Direction.TOSERVER, "UpdateAddon", this::saveAddon);
        extension.intercept(HMessage.Direction.TOSERVER, "UpdateSelector", this::saveSelector);
        extension.intercept(HMessage.Direction.TOSERVER, "UpdateAction", this::saveEffect);
        extension.intercept(HMessage.Direction.TOSERVER, "UpdateVariable", this::saveVariable);

        if (extension.chatCommands()) extension.intercept(HMessage.Direction.TOSERVER, "Chat", this::onChat);
        if (extension.chatCommands()) extension.intercept(HMessage.Direction.TOSERVER, "MoveAvatar", this::moveAvatar);

        extension.intercept(HMessage.Direction.TOSERVER, "Open", this::openWired);
        extension.intercept(HMessage.Direction.TOCLIENT, "WiredFurniTrigger", this::retrieveTriggerConf);
        extension.intercept(HMessage.Direction.TOCLIENT, "WiredFurniCondition", this::retrieveConditionConf);
        extension.intercept(HMessage.Direction.TOCLIENT, "WiredFurniAction", this::retrieveActionConf);
        extension.intercept(HMessage.Direction.TOCLIENT, "WiredFurniAddon", this::retrieveAddonConf);
        extension.intercept(HMessage.Direction.TOCLIENT, "WiredFurniSelector", this::retrieveSelectorConf);
        extension.intercept(HMessage.Direction.TOCLIENT, "WiredFurniVariable", this::retrieveVariableConf);
        extension.intercept(HMessage.Direction.TOCLIENT, "WiredAllVariablesDiffs", this::onWiredAllVariables);

        extension.intercept(HMessage.Direction.TOCLIENT, "ObjectRemove", this::onFurniRemoved);
        extension.intercept(HMessage.Direction.TOCLIENT, "RoomReady", this::onRoomReady);
    }

    private void onRoomReady(HMessage hMessage) {
        hasVariableMap = false;
        variablesMap = new HashMap<>();
    }

    private void onWiredAllVariables(HMessage hMessage) {
        if (state == PresetExportState.FETCHING_UNKNOWN_CONFIGS) {
            HPacket packet = hMessage.getPacket();
            int _allVariablesHash = packet.readInteger();
            boolean isLastChunk = packet.readBoolean();

            int removedVariablesLength = packet.readInteger();
            for(int i = 0; i < removedVariablesLength; i++) {
                packet.readString();
            }

            HashSet<HWiredVariable> variables = new HashSet<>();
            int count = packet.readInteger();
            for(int i = 0; i < count; i++) {
                int addedOrUpdated = packet.readInteger();
                variables.add(new HWiredVariable(packet));
            }

            variables.forEach(v -> {
                if(v.variableInternalType == VariableInternalType.USER_CREATED) {
                    variablesMap.put(v.name, v.id);
                }
            });

            if(isLastChunk) {
                hasVariableMap = true;
                maybeFinishExportAfterRetrieve();
            }
        }
    }

    private boolean isReady() {
        return extension.getFloorState().inRoom() && extension.furniDataReady();
    }

    private void onChat(HMessage hMessage) {
        synchronized (lock) {
            String text = hMessage.getPacket().readString(StandardCharsets.UTF_8);
            if (text.equals(":abort") || text.equals(":a")) {
                hMessage.setBlocked(true);
                if (state != PresetExportState.NONE) {
                    reset();
                    extension.sendVisualChatInfo("Aborted preset export");
                }
            } else if(text.equals(":ep") || text.equals(":exportpreset") || text.equals(":ep all") || text.equals(":exportpreset all")) {
                hMessage.setBlocked(true);

                if (state != PresetExportState.NONE) {
                    extension.sendVisualChatInfo("Already exporting preset.. finish up or abort first");
                } else if (!isReady()) {
                    extension.sendVisualChatInfo("Error: no room detected or furnidata not available");
                } else if (text.equals(":ep") || text.equals(":exportpreset")) {
                    state = PresetExportState.AWAITING_RECT1;
                    extension.sendVisualChatInfo("Select the start of the rectangle");
                } else {
                    // export all
                    rectCorner1 = new HPoint(0,0 );
                    rectCorner2 = new HPoint(100, 100);
                    state = PresetExportState.AWAITING_NAME;
                    extension.sendVisualChatInfo("Enter the name of the preset");
                }
            } else if (state == PresetExportState.AWAITING_NAME) {
                hMessage.setBlocked(true);
                if (!text.matches("[^<>:\"\\/\\\\|?*]*")) {
                    extension.sendVisualChatInfo("Invalid characters in name, don't use the following characters: &lt; &gt; : / \\ | ? *");
                    return;
                }
                int x1 = rectCorner1.getX();
                int y1 = rectCorner1.getY();
                int x2 = rectCorner2.getX();
                int y2 = rectCorner2.getY();

                int dimX = Math.abs(x1 - x2) + 1;
                int dimY = Math.abs(y1 - y2) + 1;

                if (x1 > x2) x1 = x2;
                if (y1 > y2) y1 = y2;

                attemptExport(text, x1, y1, dimX, dimY);
            }
        }
    }

    private void moveAvatar(HMessage hMessage) {
        synchronized (lock) {
            HPacket packet = hMessage.getPacket();

            if (state == PresetExportState.AWAITING_RECT1) {
                hMessage.setBlocked(true);
                int x = packet.readInteger();
                int y = packet.readInteger();
                rectCorner1 = new HPoint(x, y);

                state = PresetExportState.AWAITING_RECT2;
                extension.sendVisualChatInfo("Select the end of the rectangle");
            }
            else if(state == PresetExportState.AWAITING_RECT2) {
                hMessage.setBlocked(true);
                int x = packet.readInteger();
                int y = packet.readInteger();
                rectCorner2 = new HPoint(x, y);

                state = PresetExportState.AWAITING_NAME;
                extension.sendVisualChatInfo("Enter the name of the preset");
            }
        }
    }

    private void maybeSaveBindings(PresetWiredBase wiredBase) {
        wiredFurniBindings.remove(wiredCacheKey(wiredBase.getWiredId()));
        FloorState floorState = extension.getFloorState();
        FurniDataTools furniDataTools = extension.getFurniDataTools();

        HFloorItem wiredItem = floorState.furniFromId(wiredBase.getWiredId());
        String className = furniDataTools.getFloorItemName(wiredItem.getTypeId());

        if(requireBindings.contains(className) && wiredBase.getOptions().size() >= 4) {
            boolean bindState = wiredBase.getOptions().get(0) == 1;
            boolean bindDirection = wiredBase.getOptions().get(1) == 1;
            boolean bindPosition = wiredBase.getOptions().get(2) == 1;
            boolean bindAltitude = wiredBase.getOptions().get(3) == 1;

            List<PresetWiredFurniBinding> bindings = new ArrayList<>();
            wiredBase.getItems().forEach(bindItemId -> {
                HFloorItem bindItem = floorState.furniFromId(bindItemId);

                if (bindItem != null) {
                    PresetWiredFurniBinding binding = new PresetWiredFurniBinding(
                            bindItemId,
                            wiredBase.getWiredId(),
                            !bindPosition ? null : new HPoint(bindItem.getTile().getX(), bindItem.getTile().getY()),
                            !bindDirection ? null : bindItem.getFacing().ordinal(),
                            !bindState ? null : StateExtractor.stateFromItem(bindItem),
                            !bindAltitude ? null : (int) (Math.round(bindItem.getTile().getZ() * 100))
                    );
                    bindings.add(binding);
                }
            });

            if (bindings.size() > 0) {
                wiredFurniBindings.put(wiredCacheKey(wiredBase.getWiredId()), bindings);
            }
        }
    }

    private void saveEffect(HMessage hMessage) {
        if (isReady()) {
            PresetWiredEffect preset = new PresetWiredEffect(hMessage.getPacket());
            wiredEffectConfigs.put(wiredCacheKey(preset.getWiredId()), preset);
            maybeSaveBindings(preset);
        }
    }

    private void saveTrigger(HMessage hMessage) {
        if (isReady()) {
            PresetWiredTrigger preset = new PresetWiredTrigger(hMessage.getPacket());
            wiredTriggerConfigs.put(wiredCacheKey(preset.getWiredId()), preset);
            maybeSaveBindings(preset);
        }
    }

    private void saveAddon(HMessage hMessage) {
        if (isReady()) {
            PresetWiredAddon preset = new PresetWiredAddon(hMessage.getPacket());
            wiredAddonConfigs.put(wiredCacheKey(preset.getWiredId()), preset);
            maybeSaveBindings(preset);
        }
    }

    private void saveSelector(HMessage hMessage) {
        if (isReady()) {
            PresetWiredSelector preset = new PresetWiredSelector(hMessage.getPacket());
            wiredSelectorConfigs.put(wiredCacheKey(preset.getWiredId()), preset);
            maybeSaveBindings(preset);
        }
    }

    private void saveCondition(HMessage hMessage) {
        if (isReady()) {
            PresetWiredCondition preset = new PresetWiredCondition(hMessage.getPacket());
            wiredConditionConfigs.put(wiredCacheKey(preset.getWiredId()), preset);
            maybeSaveBindings(preset);
        }
    }

    private void saveVariable(HMessage hMessage) {
        if (isReady()) {
            PresetWiredVariable preset = new PresetWiredVariable(hMessage.getPacket());
            wiredVariableConfigs.put(wiredCacheKey(preset.getWiredId()), preset);
            maybeSaveBindings(preset);
        }
    }

    public void reset() {
        rectCorner1 = null;
        rectCorner2 = null;
        exportName = null;
        scopeIds = null;
        idsDone = null;
        idsFail = null;
        state = PresetExportState.NONE;
    }

    private void failScope(String why) {
        Consumer<String> f = idsFail;
        if (f != null) f.accept(why);
    }

    private List<HFloorItem> scopeItems() {
        List<HFloorItem> out = new ArrayList<>();
        List<Integer> ids = scopeIds;
        if (ids == null) return out;
        for (int id : ids) {
            HFloorItem f = extension.getFloorState().furniFromId(id);
            if (f != null) out.add(f);
        }
        return out;
    }

    /** Wired furni of {@code items} whose configuration is not known yet. */
    private List<Integer> unregisteredIn(List<HFloorItem> items) {
        FurniDataTools furniDataTools = extension.getFurniDataTools();
        List<Integer> unregisteredWired = new ArrayList<>();
        for (HFloorItem f : items) {
            String classname = furniDataTools.getFloorItemName(f.getTypeId());
            if (classname == null) continue;
            if (    (classname.startsWith("wf_trg_") && !wiredTriggerConfigs.containsKey(wiredCacheKey(f.getId())))
                    || (classname.startsWith("wf_cnd_") && !wiredConditionConfigs.containsKey(wiredCacheKey(f.getId())))
                    || (classname.startsWith("wf_act_") && !wiredEffectConfigs.containsKey(wiredCacheKey(f.getId())))
                    || (classname.startsWith("wf_xtra_") && !wiredAddonConfigs.containsKey(wiredCacheKey(f.getId())))
                    || (classname.startsWith("wf_slc_") && !wiredSelectorConfigs.containsKey(wiredCacheKey(f.getId())))
                    || (classname.startsWith("wf_var_") && !wiredVariableConfigs.containsKey(wiredCacheKey(f.getId())))) {
                unregisteredWired.add(f.getId());
            }
        }
        return unregisteredWired;
    }

    /** Missing wired configs of what is being exported now (the ids, or the rectangle). */
    private List<Integer> currentMissing(int x, int y, int dimX, int dimY) {
        return scopeIds != null ? unregisteredIn(scopeItems()) : unRegisteredWiredsInArea(x, y, dimX, dimY);
    }

    /**
     * Exports these furni into memory (no file): positions relative to their top-left corner and lowest floor.
     * Wired configs not seen yet are read first (opening each wired, without showing its window).
     */
    public void exportIds(Collection<Integer> ids, Consumer<PresetConfig> onDone, Consumer<String> onFail) {
        exportIds(ids, true, onDone, onFail);
    }

    /** @param keepOutside a copy in this room (true) keeps wired links to furni outside {@code ids}; a preset file (false) drops them */
    public void exportIds(Collection<Integer> ids, boolean keepOutside, Consumer<PresetConfig> onDone, Consumer<String> onFail) {
        scopeKeepOutside = keepOutside;
        boolean fetch;
        synchronized (lock) {
            if (state != PresetExportState.NONE) { onFail.accept("Já existe uma exportação em andamento."); return; }
            if (!isReady()) { onFail.accept("Sem quarto ou furnidata: recarregue o quarto."); return; }
            scopeIds = new ArrayList<>(ids);
            idsDone = onDone;
            idsFail = onFail;
            List<Integer> missing = unregisteredIn(scopeItems());
            fetch = extension.shouldExportWired() && (!missing.isEmpty() || (!hasVariableMap && hasWiredVariables()));
            if (fetch) {
                state = PresetExportState.FETCHING_UNKNOWN_CONFIGS;
                hasVariableMap = false;
                variablesMap = new HashMap<>();
                extension.sendToServer(new HPacket("WiredGetAllVariablesDiffs", HMessage.Direction.TOSERVER, 0));
                new Thread(() -> requestWiredConfigsLoop(0, 0, 0, 0), "gpresets-fetch").start();
            }
        }
        if (!fetch) finishIds();
    }

    /** Wired configs still to read for the running exportIds (0 when none runs). */
    public int exportIdsPending() {
        return scopeIds == null ? 0 : unregisteredIn(scopeItems()).size();
    }

    private void finishIds() {
        PresetConfig c;
        Consumer<PresetConfig> done;
        synchronized (lock) {
            List<HFloorItem> items = scopeItems();
            done = idsDone;
            if (items.isEmpty() || done == null) { failScope("Nenhum dos mobis está no quarto."); reset(); return; }
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
            for (HFloorItem f : items) {
                minX = Math.min(minX, f.getTile().getX()); minY = Math.min(minY, f.getTile().getY());
                maxX = Math.max(maxX, f.getTile().getX()); maxY = Math.max(maxY, f.getTile().getY());
            }
            c = build(items, minX, minY, maxX - minX + 1, maxY - minY + 1, scopeKeepOutside);
            reset();
        }
        done.accept(c);
    }

    public synchronized List<Integer> unRegisteredWiredsInArea(int x, int y, int dimX, int dimY) {
        if (isReady()) {
            FloorState floor = extension.getFloorState();
            FurniDataTools furniDataTools = extension.getFurniDataTools();

            List<Integer> unregisteredWired = new ArrayList<>();
            for (int xi = x; xi < x + dimX; xi++) {
                for (int yi = y; yi < y + dimY; yi++) {
                    floor.getFurniOnTile(xi, yi).forEach(f -> {
                        String classname = furniDataTools.getFloorItemName(f.getTypeId());
                        if (    (classname.startsWith("wf_trg_") && !wiredTriggerConfigs.containsKey(wiredCacheKey(f.getId())))
                                || (classname.startsWith("wf_cnd_") && !wiredConditionConfigs.containsKey(wiredCacheKey(f.getId())))
                                || (classname.startsWith("wf_act_") && !wiredEffectConfigs.containsKey(wiredCacheKey(f.getId())))
                                || (classname.startsWith("wf_xtra_") && !wiredAddonConfigs.containsKey(wiredCacheKey(f.getId())))
                                || (classname.startsWith("wf_slc_") && !wiredSelectorConfigs.containsKey(wiredCacheKey(f.getId())))
                                || (classname.startsWith("wf_var_") && !wiredVariableConfigs.containsKey(wiredCacheKey(f.getId())))) {
                            unregisteredWired.add(f.getId());
                        }
                    });
                }
            }

            return unregisteredWired;
        }
        return null;
    }

    /** The furni of a rectangle (base tile inside it). */
    private List<HFloorItem> itemsInArea(int x, int y, int dimX, int dimY) {
        List<HFloorItem> out = new ArrayList<>();
        FloorState floor = extension.getFloorState();
        for (int xi = x; xi < x + dimX; xi++)
            for (int yi = y; yi < y + dimY; yi++)
                out.addAll(floor.getFurniOnTile(xi, yi));
        return out;
    }

    /** Builds the preset of {@code scope}, positions relative to (x, y) and the lowest floor of the box. */
    /** @param keepOutside keep wired links to room furni outside {@code scope} under their real id (a copy in the same room) */
    private PresetConfig build(List<HFloorItem> scope, int x, int y, int dimX, int dimY, boolean keepOutside) {
            FloorState floor = extension.getFloorState();
            FurniDataTools furniDataTools = extension.getFurniDataTools();

            List<PresetFurni> allFurni = new ArrayList<>();
            List<PresetWiredCondition> allConditions = new ArrayList<>();
            List<PresetWiredEffect> allEffects = new ArrayList<>();
            List<PresetWiredTrigger> allTriggers = new ArrayList<>();
            List<PresetWiredAddon> allAddons = new ArrayList<>();
            List<PresetWiredSelector> allSelectors = new ArrayList<>();
            List<PresetWiredVariable> allVariables = new ArrayList<>();
            List<List<? extends PresetWiredBase>> wiredLists = Arrays.asList(allConditions, allEffects, allTriggers, allAddons, allSelectors, allVariables);
            List<PresetWiredFurniBinding> allBindings = new ArrayList<>();
            List<PresetAdsBackground> allAdsBackgrounds = new ArrayList<>();
            List<PresetRecolorable> allRecolorables = new ArrayList<>();



            // first pass: fill all items with copies
            for (HFloorItem f : scope) {
                {
                    {
                        String classname = furniDataTools.getFloorItemName(f.getTypeId());

                        PresetFurni presetFurni = new PresetFurni(f.getId(), classname, f.getTile(),
                                f.getFacing().ordinal(), StateExtractor.stateFromItem(f));
                        allFurni.add(presetFurni);

                        if (classname.equals("ads_background") && f.getStuff() instanceof MapStuffData) {
                            Map<String, String> stuffDataMap = (MapStuffData) f.getStuff();
                            allAdsBackgrounds.add(new PresetAdsBackground(
                                    f.getId(),
                                    stuffDataMap.get("imageUrl"),
                                    stuffDataMap.get("offsetX"),
                                    stuffDataMap.get("offsetY"),
                                    stuffDataMap.get("offsetZ")
                            ));
                        }

                        if (classname.contains("recolorable") && f.getStuff() instanceof MapStuffData) {
                            Map<String, String> stuffDataMap = (MapStuffData) f.getStuff();
                            allRecolorables.add(new PresetRecolorable(
                                    f.getId(),
                                    stuffDataMap.get("r"),
                                    stuffDataMap.get("g"),
                                    stuffDataMap.get("b")
                            ));
                        }

                        if (extension.shouldExportWired()) {
                            String key = wiredCacheKey(f.getId());

                            if (classname.startsWith("wf_trg_")) {
                                allTriggers.add(new PresetWiredTrigger(wiredTriggerConfigs.get(key)));
                            }
                            else if (classname.startsWith("wf_cnd_")) {
                                allConditions.add(new PresetWiredCondition(wiredConditionConfigs.get(key)));
                            }
                            else if (classname.startsWith("wf_act_")) {
                                allEffects.add(new PresetWiredEffect(wiredEffectConfigs.get(key)));
                            }
                            else if (classname.startsWith("wf_xtra_")) {
                                allAddons.add(new PresetWiredAddon(wiredAddonConfigs.get(key)));
                            }
                            else if (classname.startsWith("wf_slc_")) {
                                allSelectors.add(new PresetWiredSelector(wiredSelectorConfigs.get(key)));
                            }
                            else if (classname.startsWith("wf_var_")) {
                                PresetWiredVariable presetVariable = new PresetWiredVariable(wiredVariableConfigs.get(key));
                                if(hasVariableMap && (presetVariable.variableId == null || presetVariable.variableId.equals("0"))) {
                                    Optional<Map.Entry<String, String>> op = variablesMap.entrySet().stream().filter(k -> k.getKey().equals(presetVariable.getStringConfig())).findFirst();
                                    op.ifPresent(stringStringEntry -> presetVariable.variableId = stringStringEntry.getValue());
                                }
                                allVariables.add(presetVariable);
                            }

                            if (wiredFurniBindings.containsKey(key)) {
                                allBindings.addAll(wiredFurniBindings.get(key).stream()
                                        .map(b -> new PresetWiredFurniBinding(b)).collect(Collectors.toList()));
                            }
                        }
                    }
                }
            }



            // second pass: filter wired furni selections & bindings to only contain items in allFurni
            Set<Integer> allFurniIds = allFurni.stream().map(PresetFurni::getFurniId).collect(Collectors.toSet());

            Set<Integer> externalIds = new HashSet<>();
            Predicate<Integer> kept = id -> {
                if (allFurniIds.contains(id)) return true;
                if (!keepOutside || floor.furniFromId(id) == null) return false;
                externalIds.add(id);
                return true;
            };
            wiredLists.forEach(l -> l.forEach((Consumer<PresetWiredBase>) w -> {
                w.setItems(w.getItems().stream().filter(kept).collect(Collectors.toList()));
                w.setSecondItems(w.getSecondItems().stream().filter(kept).collect(Collectors.toList()));
            }));
            allBindings = allBindings.stream().filter(b -> allFurniIds.contains(b.getFurniId())).collect(Collectors.toList());




            // third pass: normalize furni IDs and subtract offset from locations
            int lowestFloorPoint = PresetUtils.lowestFloorPoint(
                    floor,
                    new HPoint(x, y),
                    new HPoint(x + dimX, y + dimY)
            );
            Map<Integer, Integer> mappedFurniIds = new HashMap<>();
            List<Integer> orderedFurniIds = allFurni.stream().map(PresetFurni::getFurniId).collect(Collectors.toList());
            for (int i = 0; i < orderedFurniIds.size(); i++) {
                mappedFurniIds.put(orderedFurniIds.get(i), i + 1);
            }

            allFurni.forEach(presetFurni -> {
                presetFurni.setFurniId(mappedFurniIds.get(presetFurni.getFurniId()));
                HPoint oldLocation = presetFurni.getLocation();
                presetFurni.setLocation(new HPoint(
                        oldLocation.getX() - x,
                        oldLocation.getY() - y,
                        oldLocation.getZ() - lowestFloorPoint
                ));
            });
            wiredLists.forEach(l -> l.forEach((Consumer<PresetWiredBase>) w -> {
                w.setWiredId(mappedFurniIds.get(w.getWiredId()));
                w.setItems(w.getItems().stream().map(i -> mappedFurniIds.getOrDefault(i, i)).toList()); // outside: real id
                w.setSecondItems(w.getSecondItems().stream().map(i -> mappedFurniIds.getOrDefault(i, i)).toList());
                w.setVariableIds(w.getVariableIds().stream().map(id -> {
                    if (!id.startsWith("s")) return id;
                    String[] idParts = id.substring(1).split("-");
                    idParts[1] = mappedFurniIds.getOrDefault(Integer.valueOf(idParts[1]), Integer.valueOf(idParts[1])).toString();
                    return "s" + String.join("-", idParts);
                }).toList());
            }));
            allBindings.forEach(b -> {
                b.setFurniId(mappedFurniIds.get(b.getFurniId()));
                b.setWiredId(mappedFurniIds.get(b.getWiredId()));
                HPoint oldLocation = b.getLocation();
                Integer oldAltitude = b.getAltitude();
                if (oldLocation != null) {
                    b.setLocation(new HPoint(
                            oldLocation.getX() - x,
                            oldLocation.getY() - y
                    ));
                }
                if (oldAltitude != null) {
                    b.setAltitude(oldAltitude - lowestFloorPoint * 100);
                }
            });
            allAdsBackgrounds.forEach(a -> {
                a.setFurniId(mappedFurniIds.get(a.getFurniId()));
            });
            allRecolorables.forEach(a -> {
                a.setFurniId(mappedFurniIds.get(a.getFurniId()));
            });


            // fourth pass: assign names to furniture based on class & remove state information from wired class
            Map<String, Integer> classToCount = new HashMap<>();
            allFurni.forEach(presetFurni -> {
                String className = presetFurni.getClassName();
                if (!classToCount.containsKey(className)) {
                    classToCount.put(className, 0);
                }
                int number = classToCount.get(className);
                classToCount.put(className, number + 1);

                String furniName = String.format("%s[%d]", className, number);
                presetFurni.setFurniName(furniName);

                if (className.startsWith("wf_trg_") || className.startsWith("wf_cnd_")
                        || className.startsWith("wf_act_") || className.startsWith("wf_xtra_")
                        || className.startsWith("wf_slc_")
                        || className.startsWith("wf_var_")) {
                    presetFurni.setState(null);
                }
            });



            PresetWireds presetWireds = new PresetWireds(allConditions, allEffects, allTriggers, allAddons, allSelectors, allVariables, variablesMap);
            PresetConfig presetConfig = new PresetConfig(allFurni, presetWireds, allBindings, allAdsBackgrounds, allRecolorables);
            Map<Integer, Integer> sourceIds = new HashMap<>();
            mappedFurniIds.forEach((realId, presetId) -> sourceIds.put(presetId, realId));
            presetConfig.setSourceIds(sourceIds);
            presetConfig.setExternalIds(externalIds);
            presetConfig.setOrigin(new HPoint(x, y));
            return presetConfig;

    }

    private void export(String name, int x, int y, int dimX, int dimY) {
        if (isReady() && (unRegisteredWiredsInArea(x, y, dimX, dimY).size() == 0 || !extension.shouldExportWired())) {
            PresetConfig presetConfig = build(itemsInArea(x, y, dimX, dimY), x, y, dimX, dimY, false);

            PresetConfigUtils.savePreset(name, presetConfig);
            extension.updateInstalledPresets();

            extension.sendVisualChatInfo(String.format(String.format("Exported \"%s\" successfully", name), name));
            extension.getLogger().log(String.format("Exported preset \"%s\" successfully", name), "green");
        }
        else {
            extension.sendVisualChatInfo("ERROR - Couldn't export due to unsufficient resources");
            extension.getLogger().log("Couldn't export due to unsufficient resources", "red");
        }
        reset();
    }

    private void requestWiredConfigsLoop(int x, int y, int dimX, int dimY) {
        try {
            LinkedList<Integer> linkedList;
            synchronized (lock) {
                linkedList = new LinkedList<>(currentMissing(x, y, dimX, dimY));
            }

            int originalRemaining = linkedList.size();

            while (state == PresetExportState.FETCHING_UNKNOWN_CONFIGS && linkedList.size() > 0) {
                Integer wiredId = linkedList.pollFirst();
//                Utils.sleep(570);
                Utils.sleep(100);
                extension.sendToServer(new HPacket("Open", HMessage.Direction.TOSERVER, wiredId));
            }

            if (state == PresetExportState.FETCHING_UNKNOWN_CONFIGS) {
                Utils.sleep(300);
                boolean retry = false;
                synchronized (lock) {
                    if (state == PresetExportState.FETCHING_UNKNOWN_CONFIGS) {
                        int remainingLeft = currentMissing(x, y, dimX, dimY).size();
                        if (remainingLeft <= originalRemaining / 2) {
                            extension.sendVisualChatInfo(String.format("WARNING - Did not retrieve all wired. Retrying %d missing wired..", remainingLeft));
                            extension.getLogger().log(String.format("Did not retrieve all wired. Retrying %d missing wired..", remainingLeft), "orange");
                            retry = true;
                        }
                        else {
                            // if it's still in this state, something failed..
                            extension.sendVisualChatInfo("ERROR - Couldn't export due to missing wired configurations");
                            failScope("Não consegui ler a configuração de " + remainingLeft + " wired(s).");
                            extension.getLogger().log("Couldn't export due to missing wired configurations", "red");
                            reset();
                        }
                    }
                }
                if (retry) {
                    requestWiredConfigsLoop(x, y, dimX, dimY);
                }
            }
        }
        catch (Exception e) {
            synchronized (lock) {
                extension.sendVisualChatInfo("ERROR - Something went wrong while fetching configurations..");
                failScope("Erro ao ler as configurações dos wireds.");
                extension.getLogger().log("Something went wrong while fetching configurations..", "red");
                reset();
            }
        }

    }

    private void maybeFinishExportAfterRetrieve() {
        if (scopeIds != null) {
            boolean ready;
            synchronized (lock) {
                ready = state == PresetExportState.FETCHING_UNKNOWN_CONFIGS && hasVariableMap
                        && unregisteredIn(scopeItems()).isEmpty();
            }
            if (ready) finishIds();
            return;
        }
        synchronized (lock) {
            if (state == PresetExportState.FETCHING_UNKNOWN_CONFIGS) {
                if (!isReady()) {
                    reset();
                    return;
                }

                int x1 = rectCorner1.getX();
                int y1 = rectCorner1.getY();
                int x2 = rectCorner2.getX();
                int y2 = rectCorner2.getY();

                int dimX = Math.abs(x1 - x2) + 1;
                int dimY = Math.abs(y1 - y2) + 1;

                if (x1 > x2) x1 = x2;
                if (y1 > y2) y1 = y2;

                int remaining = unRegisteredWiredsInArea(x1, y1, dimX, dimY).size();
                if (remaining == 0 && hasVariableMap) {
                    export(exportName, x1, y1, dimX, dimY);
                }
                else if (remaining % 10 == 0) {
                    extension.getLogger().log(String.format("%d wired configurations left to retrieve..", remaining), "orange");
                }
            }
        }
    }

    private void maybeRetrieveBindings(int typeId, PresetWiredBase wired) {
        if (isReady()) {
            FurniDataTools furniData = extension.getFurniDataTools();
            String className = furniData.getFloorItemName(typeId);
            if (requireBindings.contains(className) && !wired.getStringConfig().isEmpty()) {

                List<PresetWiredFurniBinding> bindings = new ArrayList<>();

                String[] bindingsAsStrings = wired.getStringConfig().split(";");
                for (String bindingAsString : bindingsAsStrings) {
                    String[] fields = bindingAsString.split(",");

                    int bindFurniId = Integer.parseInt(fields[0]);
                    String state = fields[1].equals("N") ? null : fields[1];
                    Integer rotation = fields[2].equals("N") ? null : Integer.parseInt(fields[2]);
                    HPoint location = fields[3].equals("N") || fields[4].equals("N") ? null :
                            new HPoint(Integer.parseInt(fields[3]), Integer.parseInt(fields[4]));
                    Integer altitude = fields.length < 6 || fields[5].equals("N") ? null : Integer.parseInt(fields[5]);

                    PresetWiredFurniBinding binding = new PresetWiredFurniBinding(bindFurniId, wired.getWiredId(), location, rotation, state, altitude);
                    bindings.add(binding);
                }

                wiredFurniBindings.put(wiredCacheKey(wired.getWiredId()), bindings);
                wired.setStringConfig("");
            }
        }
    }

    private void retrieveActionConf(HMessage hMessage) {
        if (state == PresetExportState.FETCHING_UNKNOWN_CONFIGS) {
            hMessage.setBlocked(true);
            RetrievedWiredEffect effect = RetrievedWiredEffect.fromPacket(hMessage.getPacket());
            wiredEffectConfigs.put(wiredCacheKey(effect.getWiredId()), effect);

            maybeRetrieveBindings(effect.getTypeId(), effect);
            maybeFinishExportAfterRetrieve();
        }
    }

    private void retrieveAddonConf(HMessage hMessage) {
        if (state == PresetExportState.FETCHING_UNKNOWN_CONFIGS) {
            hMessage.setBlocked(true);
            RetrievedWiredAddon addon = RetrievedWiredAddon.fromPacket(hMessage.getPacket());
            wiredAddonConfigs.put(wiredCacheKey(addon.getWiredId()), addon);

            maybeRetrieveBindings(addon.getTypeId(), addon); // not needed
            maybeFinishExportAfterRetrieve();
        }
    }

    private void retrieveSelectorConf(HMessage hMessage) {
        if (state == PresetExportState.FETCHING_UNKNOWN_CONFIGS) {
            hMessage.setBlocked(true);
            RetrievedWiredSelector selector = RetrievedWiredSelector.fromPacket(hMessage.getPacket());
            wiredSelectorConfigs.put(wiredCacheKey(selector.getWiredId()), selector);

            maybeRetrieveBindings(selector.getTypeId(), selector); // not needed
            maybeFinishExportAfterRetrieve();
        }
    }

    private void retrieveVariableConf(HMessage hMessage) {
        if (state == PresetExportState.FETCHING_UNKNOWN_CONFIGS) {
            hMessage.setBlocked(true);
            RetrievedWiredVariable variable = RetrievedWiredVariable.fromPacket(hMessage.getPacket());
            wiredVariableConfigs.put(wiredCacheKey(variable.getWiredId()), variable);

            maybeRetrieveBindings(variable.getTypeId(), variable); // not needed
            maybeFinishExportAfterRetrieve();
        }
    }

    private void retrieveConditionConf(HMessage hMessage) {
        if (state == PresetExportState.FETCHING_UNKNOWN_CONFIGS) {
            hMessage.setBlocked(true);
            RetrievedWiredCondition cond = RetrievedWiredCondition.fromPacket(hMessage.getPacket());
            wiredConditionConfigs.put(wiredCacheKey(cond.getWiredId()), cond);

            maybeRetrieveBindings(cond.getTypeId(), cond);
            maybeFinishExportAfterRetrieve();
        }
    }

    private void retrieveTriggerConf(HMessage hMessage) {
        if (state == PresetExportState.FETCHING_UNKNOWN_CONFIGS) {
            hMessage.setBlocked(true);
            RetrievedWiredTrigger trig = RetrievedWiredTrigger.fromPacket(hMessage.getPacket());
            wiredTriggerConfigs.put(wiredCacheKey(trig.getWiredId()), trig);

            maybeRetrieveBindings(trig.getTypeId(), trig);
            maybeFinishExportAfterRetrieve();
        }
    }

    private void openWired(HMessage hMessage) {
        if (state == PresetExportState.FETCHING_UNKNOWN_CONFIGS) {
            hMessage.setBlocked(true);
            extension.sendVisualChatInfo("Do not open wired while the extension is fetching configurations");
        }
    }

    private void attemptExport(String name, int x, int y, int dimX, int dimY) {
        if (isReady()) {
            List<Integer> unregisteredWired = unRegisteredWiredsInArea(x, y, dimX, dimY);
            if (((!hasVariableMap && hasWiredVariables()) || unregisteredWired.size() > 0) && extension.shouldExportWired()) {
                exportName = name;
                state = PresetExportState.FETCHING_UNKNOWN_CONFIGS;
                hasVariableMap = false;
                variablesMap = new HashMap<>();
                extension.sendToServer(new HPacket("WiredGetAllVariablesDiffs", HMessage.Direction.TOSERVER, 0));
                extension.sendVisualChatInfo(String.format(
                        "Fetching additional %s wired configurations before exporting... do not alter the room",
                        unregisteredWired.size()
                ));
                new Thread(() -> requestWiredConfigsLoop(x, y, dimX, dimY)).start();
            }
            else {
                export(name, x, y, dimX, dimY);
            }
        }
        else {
            reset();
            extension.sendVisualChatInfo("ERROR - Couldn't export due to missing floorstate or furnidata");
            extension.getLogger().log("Couldn't export due to missing floorstate or furnidata", "red");
        }
    }

    public boolean hasWiredVariables() {
        if(wiredVariableConfigs.size() > 0)
            return true;

        for(PresetWiredTrigger preset : wiredTriggerConfigs.values()) {
            if(preset.getVariableIds().size() > 0)
                return true;
        }


        for(PresetWiredAddon preset : wiredAddonConfigs.values()) {
            if(preset.getVariableIds().size() > 0)
                return true;
        }


        for(PresetWiredCondition preset : wiredConditionConfigs.values()) {
            if(preset.getVariableIds().size() > 0)
                return true;
        }


        for(PresetWiredEffect preset : wiredEffectConfigs.values()) {
            if(preset.getVariableIds().size() > 0)
                return true;
        }


        for(PresetWiredSelector preset : wiredSelectorConfigs.values()) {
            if(preset.getVariableIds().size() > 0)
                return true;
        }

        return false;
    }

    public PresetExportState getState() {
        return state;
    }


    // called from wired importer
    public void cacheWiredConfig(PresetWiredBase presetWiredBase) {

        FurniDataTools furniData = extension.getFurniDataTools();
        FloorState floorState = extension.getFloorState();
        if (furniData == null || floorState == null) return;
        HFloorItem floorItem = floorState.furniFromId(presetWiredBase.getWiredId());
        if (floorItem == null) return;
        int typeId = floorItem.getTypeId();

        String className = furniData.getFloorItemName(typeId);
        if (requireBindings.contains(className)) {
            return;
        }

        if (presetWiredBase instanceof PresetWiredCondition) {
            PresetWiredCondition condition = (PresetWiredCondition) presetWiredBase;
            wiredConditionConfigs.put(wiredCacheKey(condition.getWiredId()), condition);
        }
        if (presetWiredBase instanceof PresetWiredEffect) {
            PresetWiredEffect effect = (PresetWiredEffect) presetWiredBase;
            wiredEffectConfigs.put(wiredCacheKey(effect.getWiredId()), effect);
        }
        if (presetWiredBase instanceof PresetWiredTrigger) {
            PresetWiredTrigger trigger = (PresetWiredTrigger) presetWiredBase;
            wiredTriggerConfigs.put(wiredCacheKey(trigger.getWiredId()), trigger);
        }
        if (presetWiredBase instanceof PresetWiredAddon) {
            PresetWiredAddon addon = (PresetWiredAddon) presetWiredBase;
            wiredAddonConfigs.put(wiredCacheKey(addon.getWiredId()), addon);
        }
        if (presetWiredBase instanceof PresetWiredSelector) {
            PresetWiredSelector selector = (PresetWiredSelector) presetWiredBase;
            wiredSelectorConfigs.put(wiredCacheKey(selector.getWiredId()), selector);
        }
        if (presetWiredBase instanceof PresetWiredVariable) {
            PresetWiredVariable variable = (PresetWiredVariable) presetWiredBase;
            wiredVariableConfigs.put(wiredCacheKey(variable.getWiredId()), variable);
        }
    }

    private void onFurniRemoved(HMessage hMessage) {
        int furniId = Integer.parseInt(hMessage.getPacket().readString());
        String key = wiredCacheKey(furniId);

        wiredTriggerConfigs.remove(key);
        wiredConditionConfigs.remove(key);
        wiredEffectConfigs.remove(key);
        wiredSelectorConfigs.remove(key);
        wiredAddonConfigs.remove(key);
        wiredVariableConfigs.remove(key);
    }

    /** Drops what is known of this wired, so the next export reads it from the server again. */
    public void forget(int furniId) {
        String k = wiredCacheKey(furniId);
        wiredConditionConfigs.remove(k); wiredEffectConfigs.remove(k); wiredTriggerConfigs.remove(k);
        wiredAddonConfigs.remove(k); wiredSelectorConfigs.remove(k); wiredVariableConfigs.remove(k);
        wiredFurniBindings.remove(k);
    }

    /** The known configuration of a wired, with real ids, for checking by hand; null if unknown. */
    public String describeCached(int furniId) {
        String k = wiredCacheKey(furniId);
        PresetWiredBase w = wiredTriggerConfigs.get(k);
        if (w == null) w = wiredEffectConfigs.get(k);
        if (w == null) w = wiredConditionConfigs.get(k);
        if (w == null) w = wiredAddonConfigs.get(k);
        if (w == null) w = wiredSelectorConfigs.get(k);
        if (w == null) w = wiredVariableConfigs.get(k);
        if (w == null) return null;
        List<PresetWiredFurniBinding> b = wiredFurniBindings.get(k);
        return w.getClass().getSimpleName().replace("Retrieved", "").replace("Preset", "")
                + " opções=" + w.getOptions() + " texto=\"" + w.getStringConfig() + "\""
                + " mobis=" + w.getItems() + " mobis2=" + w.getSecondItems()
                + " fontes=" + w.getPickedFurniSources() + "/" + w.getPickedUserSources()
                + " variáveis=" + w.getVariableIds() + (b == null ? "" : " ligações=" + b.size());
    }

    private String wiredCacheKey(int id) {
        return extension.getFloorState().getRoomId() + "-" + id;
    }

    public void clearCache() {
        synchronized (lock) {
            if (state != PresetExportState.FETCHING_UNKNOWN_CONFIGS) {
                wiredTriggerConfigs.clear();
                wiredConditionConfigs.clear();
                wiredEffectConfigs.clear();
                wiredSelectorConfigs.clear();
                wiredAddonConfigs.clear();
                wiredVariableConfigs.clear();
                hasVariableMap = false;
                variablesMap = new HashMap<>();
            }
        }
    }
}
