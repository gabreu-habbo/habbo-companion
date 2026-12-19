package extension.tools;

import extension.logger.Logger;
import furnidata.FurniDataTools;
import game.FloorState;
import game.Inventory;
import game.RoomPermissions;
import gearth.extensions.ExtensionBase;
import gearth.extensions.IExtension;
import gearth.extensions.parsers.HFloorItem;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;

/** What the G-Presets export/import engine needs from the extension that runs it (G-Presets or G-Build). */
public interface PresetHost {

    /** The G-Earth extension the packets go through. */
    IExtension ext();

    default void intercept(HMessage.Direction d, String name, ExtensionBase.MessageListener l) { ext().intercept(d, name, l); }
    default boolean sendToServer(HPacket p) { return ext().sendToServer(p); }

    /** False when another UI drives the engine: no ":ip"/":ep" chat commands and no avatar-click steps. */
    default boolean chatCommands() { return true; }

    void sendVisualChatInfo(String text);
    FloorState getFloorState();
    FurniDataTools getFurniDataTools();
    boolean furniDataReady();
    Inventory getInventory();
    RoomPermissions getPermissions();
    HFloorItem stackTile();
    StackTileSetting getStackTileSetting();
    boolean allowIncompleteBuilds();
    /** For hosts where the caller decides it per run (G-Build's copy); G-Presets keeps its checkbox. */
    default void setAllowIncompleteBuilds(boolean allow) {}
    /** Furni the engine must never move (a copy's originals); G-Presets has none. */
    default java.util.Set<Integer> untouchable() { return java.util.Set.of(); }
    /** Loads what an import needs if it is missing (room data, inventory), waiting up to a few seconds. */
    default void ensureLoaded() {}
    boolean shouldExportWired();
    int getSafeFeedbackTimeout();
    Logger getLogger();
    void updateInstalledPresets();
    GPresetExporter getExporter();
}
