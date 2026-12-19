package extension.tools;

import extension.logger.Logger;
import furnidata.FurniDataTools;
import game.FloorState;
import game.Inventory;
import game.RoomPermissions;
import gearth.extensions.ExtensionBase;
import gearth.extensions.ExtensionInfo;
import gearth.extensions.IExtension;
import gearth.extensions.OnConnectionListener;
import gearth.extensions.parsers.HFloorItem;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;
import gearth.services.packet_info.PacketInfoManager;

import java.util.*;

/** A PresetHost for tests: records intercepts and sent packets; feeds packets to the registered listeners. */
public class FakePresetHost implements PresetHost {

    public final List<String> intercepts = new ArrayList<>();
    public final List<HPacket> toServer = new java.util.concurrent.CopyOnWriteArrayList<>();
    public final List<String> whispers = new java.util.concurrent.CopyOnWriteArrayList<>();
    public final Map<String, List<ExtensionBase.MessageListener>> listeners = new HashMap<>();
    public boolean chatCommands = true, allowIncomplete = false;
    public final Logger logger = new Logger();
    public FloorState floor;
    public Inventory inventory;
    public RoomPermissions permissions;
    public FurniDataTools furniData;
    public HFloorItem stackTile;
    public GPresetExporter exporter;
    /** Plays the server: called after each packet the engine sends. */
    public volatile java.util.function.Consumer<HPacket> onSend = p -> {};

    public final IExtension ext = new IExtension() {
        @Override public boolean sendToClient(HPacket p) { return true; }
        @Override public boolean sendToServer(HPacket p) { toServer.add(p); onSend.accept(p); return true; }
        @Override public void intercept(HMessage.Direction d, int id, ExtensionBase.MessageListener l) { }
        @Override public void intercept(HMessage.Direction d, String name, ExtensionBase.MessageListener l) {
            intercepts.add(d + " " + name);
            listeners.computeIfAbsent(d + " " + name, k -> new ArrayList<>()).add(l);
        }
        @Override public void intercept(HMessage.Direction d, ExtensionBase.MessageListener l) { }
        @Override public boolean requestFlags(ExtensionBase.FlagsCheckListener l) { return false; }
        @Override public void writeToConsole(String a, String b) { }
        @Override public void writeToConsole(String a) { }
        @Override public void onConnect(OnConnectionListener l) { }
        @Override public void initExtension() { }
        @Override public void onClick() { }
        @Override public void onStartConnection() { }
        @Override public void onEndConnection() { }
        @Override public ExtensionInfo getInfoAnnotations() { return null; }
        @Override public boolean canLeave() { return true; }
        @Override public boolean canDelete() { return true; }
        @Override public PacketInfoManager getPacketInfoManager() { return null; }
    };

    /** Delivers a packet to every listener registered for its direction and name. */
    public HMessage feed(HMessage.Direction d, String name, HPacket p) {
        HMessage m = new HMessage(p, d, 0);
        for (ExtensionBase.MessageListener l : listeners.getOrDefault(d + " " + name, List.of())) {
            p.resetReadIndex();
            l.act(m);
        }
        return m;
    }

    public List<String> sentNames() {
        List<String> out = new ArrayList<>();
        for (HPacket p : toServer) out.add(p.toString());
        return out;
    }

    @Override public IExtension ext() { return ext; }
    @Override public boolean chatCommands() { return chatCommands; }
    @Override public void sendVisualChatInfo(String text) { whispers.add(text); }
    @Override public FloorState getFloorState() { return floor; }
    @Override public FurniDataTools getFurniDataTools() { return furniData; }
    @Override public boolean furniDataReady() { return furniData != null; }
    @Override public Inventory getInventory() { return inventory; }
    @Override public RoomPermissions getPermissions() { return permissions; }
    @Override public HFloorItem stackTile() { return stackTile; }
    @Override public StackTileSetting getStackTileSetting() { return StackTileSetting.Small; }
    @Override public boolean allowIncompleteBuilds() { return allowIncomplete; }
    @Override public void setAllowIncompleteBuilds(boolean allow) { allowIncomplete = allow; }
    @Override public boolean shouldExportWired() { return true; }
    @Override public int getSafeFeedbackTimeout() { return 0; }
    @Override public Logger getLogger() { return logger; }
    @Override public void updateInstalledPresets() { }
    @Override public GPresetExporter getExporter() { return exporter; }
}
