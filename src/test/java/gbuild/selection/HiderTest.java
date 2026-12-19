package gbuild.selection;

import gearth.protocol.HPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HiderTest {

    final List<String> sent = new ArrayList<>();
    final Hider hider = new Hider(p -> sent.add(describe(p)));

    /** WiredFurniTransparency: ids (wall items negative), percent, click-through. */
    static String describe(HPacket p) {
        p.resetReadIndex();
        int n = p.readInteger();
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < n; i++) ids.add(p.readInteger());
        return ids + " " + p.readInteger() + " " + p.readBoolean();
    }

    @Test
    void aClickedFurniBecomesInvisibleAndClicksGoThroughIt() {
        hider.hide(5, false);
        hider.hide(7, true);
        assertEquals(List.of("[5] 100 true", "[-7] 100 true"), sent);
        assertEquals(2, hider.count());
    }

    @Test
    void theSameFurniTwiceIsHiddenOnce() {
        hider.hide(5, false);
        hider.hide(5, false);
        assertEquals(1, sent.size());
        assertEquals(1, hider.count());
    }

    @Test
    void showAllBringsEveryHiddenFurniBack() {
        hider.hide(5, false);
        hider.hide(7, true);
        sent.clear();
        hider.showAll();
        assertEquals(List.of("[5, -7] 0 false"), sent);
        assertEquals(0, hider.count());
        hider.showAll();
        assertEquals(1, sent.size(), "nothing to show: nothing sent");
    }

    @Test
    void leavingTheRoomForgetsWithoutSendingAnything() {
        hider.hide(5, false);
        sent.clear();
        hider.forget();
        assertEquals(0, hider.count());
        assertEquals(List.of(), sent);
    }

    @Test
    void inHideModeAClickOnAKnownFurniHidesItBeforeAnythingElse() {
        assertTrue(InGameSelector.hides(true, false, false, true, false));
        assertTrue(InGameSelector.hides(true, false, false, false, true));
        assertFalse(InGameSelector.hides(true, false, false, false, false), "unknown furni: the click goes to the game");
        assertFalse(InGameSelector.hides(false, false, false, true, false), "hide mode off");
        assertFalse(InGameSelector.hides(true, true, false, true, false), "a ghost or G-Build's own move");
        assertFalse(InGameSelector.hides(true, false, true, true, false), "choosing a furni (piso, lajota) comes first");
    }
}
