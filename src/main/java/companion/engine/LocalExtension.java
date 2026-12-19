package companion.engine;

import gearth.extensions.ExtensionBase;
import gearth.extensions.ExtensionInfo;
import gearth.misc.HostInfo;
import gearth.protocol.HPacket;
import gearth.services.packet_info.PacketInfoManager;

import java.util.HashMap;
import java.util.function.Consumer;

/**
 * Stands where G-Earth's extension socket used to be: a tool written as a G-Earth extension form talks to this,
 * and this talks to the engine in the same process. Nothing waits on another program.
 */
public final class LocalExtension extends ExtensionBase {

    public interface Wire {
        boolean toServer(HPacket p);
        boolean toClient(HPacket p);
    }

    /** What the hosted tool does when the game connects or goes; defaults do nothing. */
    public interface Lifecycle {
        default void init() { }
        default void started() { }
        default void ended() { }
    }

    private final ExtensionInfo info;
    private final Wire wire;
    private volatile Lifecycle tool = new Lifecycle() { };
    private volatile Consumer<String> console = s -> { };

    public LocalExtension(ExtensionInfo info, Wire wire) {
        this.info = info;
        this.wire = wire;
        updateHostInfo(new HostInfo("", "Habbo Companion", new HashMap<>()));
    }

    public void setTool(Lifecycle tool) { this.tool = tool; }

    public void setConsole(Consumer<String> console) { this.console = console; }

    /** The game connected: tools learn the packet names and which hotel, as G-Earth told them. */
    public void connected(Engine.Hotel h, PacketInfoManager packets) {
        if (packets != null) setPacketInfoManager(packets);
        getOnConnectionObservable().fireEvent(l -> l.onConnection(h.host(), h.port(), h.version(), h.client(), h.type()));
        onStartConnection();
    }

    @Override public boolean sendToServer(HPacket p) { return wire.toServer(p); }
    @Override public boolean sendToClient(HPacket p) { return wire.toClient(p); }
    @Override public boolean requestFlags(FlagsCheckListener l) { return false; }
    @Override public void writeToConsole(String colour, String s) { console.accept(s); }
    @Override public void writeToConsole(String s) { console.accept(s); }
    @Override public void initExtension() { tool.init(); }
    @Override public void onStartConnection() { tool.started(); }
    @Override public void onEndConnection() { tool.ended(); }
    @Override public ExtensionInfo getInfoAnnotations() { return info; }
    @Override public boolean canLeave() { return true; }
    @Override public boolean canDelete() { return true; }
}
