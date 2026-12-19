package gbuild;

import gbuild.ghost.GhostController;
import gbuild.move.MoveEngine;
import gbuild.room.FloorFurni;
import gbuild.room.FloorItemCache;
import gbuild.room.RoomModel;
import gbuild.selection.GhostPackets;
import gbuild.selection.Selection;
import gbuild.selection.SelectionHighlighter;
import gearth.extensions.parsers.HFloorItem;
import gearth.protocol.HPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ScreenEffectsTest {

    final List<String> client = new ArrayList<>();
    final int[] pickCancels = {0};
    final RoomModel room = new RoomModel();
    final FloorItemCache cache = new FloorItemCache();
    final Selection selection = new Selection();
    final SelectionHighlighter look = new SelectionHighlighter(selection, p -> client.add(describe(p)));
    final GhostController ghost = new GhostController(room, cache, selection,
            new MoveEngine((n, a) -> {}, ms -> {}, Runnable::run), p -> client.add(describe(p)), s -> {},
            (ms, r) -> r.run(), look::refresh);
    final ScreenEffects screen = new ScreenEffects(ghost, look, selection, () -> pickCancels[0]++);

    ScreenEffectsTest() {
        room.setFloorPlan("00\r00\r");
        room.putFloor(new FloorFurni(1, 5, 0, 0, 0, 0));
        HPacket p = new HPacket(0);
        p.appendInt(1); p.appendInt(5); p.appendInt(0); p.appendInt(0); p.appendInt(0);
        p.appendString("0.0"); p.appendString("0.5");
        p.appendInt(0); p.appendInt(0); p.appendString("0");
        p.appendInt(-1); p.appendInt(0); p.appendInt(7);
        cache.put(new HFloorItem(p));
        look.setEnabled(true);
        selection.set(Set.of(1), Set.of());
    }

    static String describe(HPacket p) {
        p.resetReadIndex();
        String n = p.packetIncompleteIdentifier();
        if (n.equals("ObjectRemove")) return n + " " + p.readString();
        if (n.equals("WiredFurniHighlight")) {
            int c = p.readInteger();
            List<Integer> ids = new ArrayList<>();
            for (int i = 0; i < c; i++) ids.add(p.readInteger());
            return n + " " + ids + " t" + p.readInteger() + " s" + p.readInteger();
        }
        return n;
    }

    @Test
    void closingTheWindowLeavesNothingInTheRoom() {
        ghost.confirm();
        client.clear();
        screen.removeAll();
        assertFalse(ghost.active());
        assertTrue(client.contains("ObjectRemove " + GhostPackets.ghostId(1)), client.toString());
        assertTrue(client.contains("WiredFurniHighlight [1] t0 s0"), "white outline off: " + client);
        assertFalse(look.isEnabled());
        assertEquals(1, pickCancels[0], "a pending \"Escolher lajota\" must not swallow the next click in game");
    }

    @Test
    void reopeningShowsTheSelectionAgain() {
        screen.removeAll();
        client.clear();
        screen.restore();
        assertTrue(look.isEnabled());
        assertTrue(client.contains("WiredFurniHighlight [1] t0 s100"), client.toString());
    }

    @Test
    void clearSelectionAlsoRemovesTheGhost() {
        ghost.confirm();
        client.clear();
        screen.clearSelection();
        assertFalse(ghost.active());
        assertTrue(selection.isEmpty());
        assertTrue(client.contains("ObjectRemove " + GhostPackets.ghostId(1)), client.toString());
        assertTrue(client.contains("WiredFurniHighlight [1] t0 s0"), client.toString());
        assertTrue(look.isEnabled(), "the outline stays on for the next selection");
    }
}
