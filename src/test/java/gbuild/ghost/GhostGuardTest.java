package gbuild.ghost;

import gbuild.selection.GhostPackets;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GhostGuardTest {

    static HPacket out(Object... ints) {
        HPacket p = new HPacket("MoveObject", HMessage.Direction.TOSERVER);
        for (Object o : ints) p.appendInt((Integer) o);
        return p;
    }

    @Test
    void firstIntGhostIsBlocked() {
        assertTrue(GhostGuard.aboutGhost("MoveObject", out(GhostPackets.ghostId(5), 1, 2, 0)));
    }

    @Test
    void pickupLayoutCategoryThenIdIsBlocked() {
        assertTrue(GhostGuard.aboutGhost("PickupObject", out(2, GhostPackets.ghostId(5))), "PickupObject is [category, id]");
    }

    @Test
    void realFurniPass() {
        assertFalse(GhostGuard.aboutGhost("PickupObject", out(2, 5)));
        assertFalse(GhostGuard.aboutGhost("MoveObject", out(5, 1, 2, 0)));
        assertFalse(GhostGuard.aboutGhost("MoveObject", new HPacket("MoveObject", HMessage.Direction.TOSERVER)));
    }

    @Test
    void readIndexIsLeftAtTheStart() {
        HPacket p = out(2, GhostPackets.ghostId(5));
        GhostGuard.aboutGhost("PickupObject", p);
        assertEquals(2, p.readInteger());
    }

    @Test
    void textThatLooksLikeAGhostIdIsNeverBlocked() {
        // "myworld_view": the bytes "worl" read as an int fall in the ghost id range; this blocked the navigator
        HPacket search = new HPacket("NewNavigatorSearch", HMessage.Direction.TOSERVER);
        search.appendString("myworld_view").appendString("");
        assertTrue(GhostController.isGhost(search.readInteger(10)), "the bytes really do look like a ghost id");
        assertFalse(GhostGuard.aboutGhost("NewNavigatorSearch", search));
    }

    @Test
    void onlyPickupCarriesTheIdSecond() {
        assertFalse(GhostGuard.aboutGhost("MoveObject", out(5, GhostPackets.ghostId(5))));
        assertTrue(GhostGuard.GUARDED.contains("UseFurniture"));
    }
}
