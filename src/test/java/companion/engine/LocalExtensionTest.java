package companion.engine;

import gearth.extensions.ExtensionInfo;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;
import gearth.protocol.connection.HClient;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LocalExtensionTest {

    @ExtensionInfo(Title = "t", Description = "d", Version = "1", Author = "a")
    static class Info { }

    final List<HPacket> toServer = new ArrayList<>(), toClient = new ArrayList<>();
    final LocalExtension ext = new LocalExtension(Info.class.getAnnotation(ExtensionInfo.class), new LocalExtension.Wire() {
        public boolean toServer(HPacket p) { toServer.add(p); return true; }
        public boolean toClient(HPacket p) { toClient.add(p); return true; }
    });

    @Test
    void toolsSeeAndCanBlockGamePackets() {
        ext.intercept(HMessage.Direction.TOSERVER, 1234, m -> m.setBlocked(true));
        HMessage m = new HMessage(new HPacket(1234), HMessage.Direction.TOSERVER, 0);
        ext.modifyMessage(m);
        assertTrue(m.isBlocked());
    }

    @Test
    void sentPacketsGoStraightToTheConnection() {
        HPacket p = new HPacket(55);
        assertTrue(ext.sendToServer(p));
        assertEquals(List.of(p), toServer);
        assertTrue(toClient.isEmpty());
    }

    @Test
    void everyConnectionTellsTheToolsWhichHotel() {
        List<String> seen = new ArrayList<>();
        ext.onConnect((host, port, version, client, type) -> seen.add(host + ":" + port + " " + version + " " + type));
        ext.connected(new Engine.Hotel("game-br.habbo.com", 30000, "WIN63-1", "flash", HClient.FLASH), null);
        ext.connected(new Engine.Hotel("game-br.habbo.com", 30000, "WIN63-2", "flash", HClient.FLASH), null);
        assertEquals(List.of("game-br.habbo.com:30000 WIN63-1 FLASH", "game-br.habbo.com:30000 WIN63-2 FLASH"), seen);
    }
}
