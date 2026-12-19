package gbuild.selection;

import gearth.protocol.HPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SelectionHighlighterTest {

    /** "type/strength/color" of a WiredFurniHighlight packet. */
    private static String sig(HPacket p) {
        p.resetReadIndex();
        int n = p.readInteger();
        for (int i = 0; i < n; i++) p.readInteger();
        return String.format("%d/%d/%06X", p.readInteger(), p.readInteger(), p.readInteger());
    }

    private static List<String> sigs(List<HPacket> l) {
        List<String> out = new ArrayList<>();
        for (HPacket p : l) out.add(sig(p));
        return out;
    }

    @Test
    void selectedFurniGetAFirmWhiteOutline() {
        Selection sel = new Selection();
        List<HPacket> sent = new ArrayList<>();
        SelectionHighlighter h = new SelectionHighlighter(sel, sent::add);
        h.setEnabled(true);

        sel.toggleFloor(4);
        assertEquals(List.of("0/100/FFFFFF"), sigs(sent));

        sent.clear();
        sel.toggleFloor(4);
        assertEquals(List.of("0/0/FFFFFF"), sigs(sent));
    }

    @Test
    void enablingShowsTheWholeSelectionAndDisablingClearsIt() {
        Selection sel = new Selection();
        List<HPacket> sent = new ArrayList<>();
        SelectionHighlighter h = new SelectionHighlighter(sel, sent::add);
        sel.toggleFloor(1);
        assertTrue(sent.isEmpty(), "nothing while disabled");

        h.setEnabled(true);
        h.setEnabled(false);
        assertEquals(List.of("0/100/FFFFFF", "0/0/FFFFFF"), sigs(sent));
    }

    @Test
    void refreshPaintsTheSelectionAgainAfterTheGameRedrewMovedFurni() {
        Selection sel = new Selection();
        List<HPacket> sent = new ArrayList<>();
        SelectionHighlighter h = new SelectionHighlighter(sel, sent::add);
        h.setEnabled(true);
        sel.toggleFloor(4);
        sel.toggleFloor(5);
        sent.clear();
        h.refresh();
        assertEquals(List.of("0/100/FFFFFF"), sigs(sent));

        sent.clear();
        h.setEnabled(false);
        sent.clear();
        h.refresh();
        assertTrue(sent.isEmpty(), "nothing when the look is off");
    }

    /** Wall ids (positive) of a WiredFurniHighlight packet plus its strength, e.g. "[7] 0". */
    private static String walls(HPacket p) {
        p.resetReadIndex();
        int n = p.readInteger();
        List<Integer> w = new ArrayList<>();
        for (int i = 0; i < n; i++) { int id = p.readInteger(); if (id < 0) w.add(-id); }
        p.readInteger();
        return w + " " + p.readInteger();
    }

    @Test
    void theWallOutlineCanBeTurnedOffAndBackOnWithoutTouchingFloorFurni() {
        Selection sel = new Selection();
        List<HPacket> sent = new ArrayList<>();
        SelectionHighlighter h = new SelectionHighlighter(sel, sent::add);
        h.setEnabled(true);
        sel.toggleFloor(1);
        sel.toggleWall(7);
        sent.clear();

        h.setWallOutline(false);
        assertEquals(List.of("[7] 0"), sent.stream().map(SelectionHighlighterTest::walls).toList());
        sent.clear();
        sel.toggleWall(8);
        h.refresh();
        assertTrue(sent.stream().allMatch(p -> walls(p).startsWith("[] ")), "no wall outline while it is off");
        assertFalse(h.wallOutline());

        sent.clear();
        h.setWallOutline(true);
        assertEquals(1, sent.size());
        assertTrue(walls(sent.get(0)).matches("\\[(7, 8|8, 7)\\] 100"), walls(sent.get(0)));
    }
}
