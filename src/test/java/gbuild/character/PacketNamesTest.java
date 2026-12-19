package gbuild.character;

import gearth.protocol.HMessage;
import gearth.services.packet_info.PacketInfo;
import gearth.services.packet_info.PacketInfoManager;
import org.junit.jupiter.api.Test;

import java.util.List;

import static gearth.protocol.HMessage.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

class PacketNamesTest {

    static PacketInfo info(HMessage.Direction d, int id, String name) { return new PacketInfo(d, id, null, name, null, "test"); }

    final PacketInfoManager names = new PacketInfoManager("v", List.of(
            info(TOSERVER, 3167, "DanceMessageComposer"),
            info(TOSERVER, 3198, "MoveObject"),
            info(TOCLIENT, 537, "UserChangeMessageEvent")));

    @Test
    void shortNamesFindTheHotelsLongNames() {
        assertEquals("DanceMessageComposer", PacketNames.resolve(names, TOSERVER, "Dance"));
        assertEquals("UserChangeMessageEvent", PacketNames.resolve(names, TOCLIENT, "UserChange"));
    }

    @Test
    void exactNamesWin() {
        assertEquals("MoveObject", PacketNames.resolve(names, TOSERVER, "MoveObject"));
    }

    @Test
    void unknownOrWrongDirectionIsNull() {
        assertNull(PacketNames.resolve(names, TOCLIENT, "Dance"));
        assertNull(PacketNames.resolve(names, TOSERVER, "Nada"));
        assertNull(PacketNames.resolve(null, TOSERVER, "Dance"));
    }

    @Test
    void headerIdOfAShortName() {
        assertEquals(3167, PacketNames.header(names, TOSERVER, "Dance"));
        assertEquals(-1, PacketNames.header(names, TOSERVER, "Nada"));
    }
}
