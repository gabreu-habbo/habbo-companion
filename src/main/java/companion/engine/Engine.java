package companion.engine;

import gearth.app.protocol.HConnection;
import gearth.app.protocol.connection.HState;
import gearth.app.protocol.connection.packetsafety.PacketSafetyManager;
import gearth.app.protocol.connection.proxy.ProxyProviderFactory;
import gearth.app.protocol.connection.proxy.SocksConfiguration;
import gearth.app.services.extension_handler.ExtensionHandler;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;
import gearth.protocol.connection.HClient;
import gearth.services.packet_info.PacketInfoManager;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * G-Earth's connection engine (MIT, sirjonasxx) inside our own process: no G-Earth window, no extension sockets.
 * Waits for Habbo, and after the game closes it waits for it again by itself.
 */
public final class Engine {

    public record Hotel(String host, int port, String version, String client, HClient type) { }

    public enum Status { STARTING, WAITING, JOINING, CONNECTED, NO_PERMISSION, STOPPED }

    public interface Events {
        void status(Status s);
        void connected(Hotel hotel, PacketInfoManager packets);
        void disconnected();
    }

    private static final SocksConfiguration NO_SOCKS = new SocksConfiguration() {
        public boolean useSocks() { return false; }
        public int getSocksPort() { return 0; }
        public String getSocksHost() { return ""; }
        public boolean onlyUseIfNeeded() { return true; }
    };

    private final HConnection c = new HConnection();
    private final Reconnect policy = new Reconnect();
    private final LoginGate login = new LoginGate();
    private final Events events;
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "companion-engine");
        t.setDaemon(true);
        return t;
    });

    public Engine(Consumer<HMessage> tools, Consumer<Throwable> errors, Events events) {
        this.events = events;
        ProxyProviderFactory.setSocksConfig(NO_SOCKS);   // the G-Earth window normally fills this in
        c.setExtensionHandler(new ExtensionHandler(m -> {
            tools.accept(m);
            if (loginAccepted(m)) worker.execute(this::announce);
        }, errors));
        c.getStateObservable().addListener(this::changed);
    }

    public void start() {
        worker.execute(() -> {
            policy.starting();
            events.status(Status.STARTING);
            try {
                c.start(HClient.FLASH);
            } catch (RuntimeException e) {
                events.status(Status.NO_PERMISSION);
            }
        });
    }

    /** Ends the connection and puts the hosts file back; waits a little for that. */
    public void stop() {
        policy.closing();
        try {
            c.abort();
            for (int i = 0; i < 30 && c.getState() != HState.NOT_CONNECTED; i++) Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException ignored) {
        }
        worker.shutdownNow();
        events.status(Status.STOPPED);
    }

    public boolean toServer(HPacket p) { return c.sendToServer(p); }

    /** Packets to the game only change what this player sees, so they never need the "seen before" rule. */
    public boolean toClient(HPacket p) {
        PacketInfoManager names = c.getPacketInfoManager();
        if (!p.isPacketComplete() && names != null) p.completePacket(names);
        if (p.isPacketComplete() && c.getHotelVersion() != null)
            PacketSafetyManager.PACKET_SAFETY_MANAGER.getPacketContainer(c.getHotelVersion()).validateSafePacket(p.headerId(), HMessage.Direction.TOCLIENT);
        return c.sendToClient(p);
    }

    /**
     * G-Earth only lets a tool send the server a kind of packet the game itself has already sent this session.
     * These few are trusted from the start: one-click character actions whose shape matches the game's own buttons.
     */
    public void trustToServer(java.util.Collection<String> names) { trusted = java.util.List.copyOf(names); }

    private volatile java.util.List<String> trusted = java.util.List.of();

    private void trust() {
        PacketInfoManager names = c.getPacketInfoManager();
        String version = c.getHotelVersion();
        if (names == null || version == null) return;
        var safe = PacketSafetyManager.PACKET_SAFETY_MANAGER.getPacketContainer(version);
        for (String n : trusted) {
            int id = gbuild.character.PacketNames.header(names, HMessage.Direction.TOSERVER, n);
            if (id >= 0) safe.validateSafePacket(id, HMessage.Direction.TOSERVER);
        }
    }

    public boolean connected() { return c.getState() == HState.CONNECTED; }

    /** The hotel accepted the login: only now may the tools hear of the game and talk to the server. */
    private void announce() {
        if (c.getState() != HState.CONNECTED) return;
        trust();
        events.connected(new Hotel(c.getDomain(), c.getServerPort(), c.getHotelVersion(),
                c.getClientIdentifier(), c.getClientType()), c.getPacketInfoManager());
        events.status(Status.CONNECTED);
    }

    private boolean loginAccepted(HMessage m) {
        if (m.getDestination() != HMessage.Direction.TOCLIENT) return false;
        PacketInfoManager names = c.getPacketInfoManager();
        if (names == null) return false;
        for (var info : names.getAllPacketInfoFromHeaderId(HMessage.Direction.TOCLIENT, m.getPacket().headerId()))
            if (login.passes(HMessage.Direction.TOCLIENT, info.getName())) return true;
        return false;
    }

    private void changed(HState was, HState now) {
        switch (now) {
            case WAITING_FOR_CLIENT -> events.status(Status.WAITING);
            case CONNECTED -> {
                login.reset();
                events.status(Status.JOINING);
                worker.schedule(() -> { if (login.force()) announce(); }, 25, TimeUnit.SECONDS);
            }
            default -> { }
        }
        if (now == HState.NOT_CONNECTED && (was == HState.CONNECTED || was == HState.ABORTING)) events.disconnected();
        switch (policy.changed(was, now)) {
            case RESTART -> worker.schedule(this::start, 1, TimeUnit.SECONDS);
            case GIVE_UP -> events.status(Status.NO_PERMISSION);
            case NOTHING -> { }
        }
    }
}
