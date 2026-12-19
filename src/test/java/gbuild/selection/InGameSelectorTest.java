package gbuild.selection;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InGameSelectorTest {

    @Test
    void doubleClickTogglesOnlyOnce() {
        InGameSelector.ToggleDebounce d = new InGameSelector.ToggleDebounce(400);
        assertTrue(d.accept(10, 1_000));
        assertFalse(d.accept(10, 1_250));
        assertFalse(d.accept(10, 1_300));
        assertTrue(d.accept(10, 1_900));
    }

    @Test
    void debounceIsPerFurni() {
        InGameSelector.ToggleDebounce d = new InGameSelector.ToggleDebounce(400);
        assertTrue(d.accept(10, 1_000));
        assertTrue(d.accept(11, 1_050));
    }

    @Test
    void selectionModeIsOffByDefault() {
        assertFalse(InGameSelector.DEFAULT_SELECTION_MODE);
    }

    @Test
    void ownMovesFromTheArrowsAreNeverBlocked() {
        assertFalse(InGameSelector.blocks(true, 5, id -> id == 5), "G-Build moving furni 5 itself");
        assertTrue(InGameSelector.blocks(true, 6, id -> id == 5), "the user's click on 6 is a selection click");
        assertFalse(InGameSelector.blocks(false, 6, id -> false), "selection mode off");
    }

    @Test
    void decideMatrix() {
        assertEquals(InGameSelector.Action.PASS, InGameSelector.decide(true, true, true, true), "ghost packets are not ours");
        assertEquals(InGameSelector.Action.PICK, InGameSelector.decide(false, false, false, true), "armed pick, any mode");
        assertEquals(InGameSelector.Action.BLOCK_ONLY, InGameSelector.decide(true, true, false, false), "locked selection");
        assertEquals(InGameSelector.Action.TOGGLE, InGameSelector.decide(true, false, false, false));
        assertEquals(InGameSelector.Action.PASS, InGameSelector.decide(false, true, false, false), "mode off");
    }

    @Test
    void pickupCarriesTheIdSecond() {
        gearth.protocol.HPacket pick = new gearth.protocol.HPacket("PickupObject", gearth.protocol.HMessage.Direction.TOSERVER);
        pick.appendInt(2); pick.appendInt(55);
        assertEquals(55, InGameSelector.furniId("PickupObject", pick));
        gearth.protocol.HPacket click = new gearth.protocol.HPacket("ClickFurni", gearth.protocol.HMessage.Direction.TOSERVER);
        click.appendInt(55); click.appendInt(0);
        assertEquals(55, InGameSelector.furniId("ClickFurni", click));
        assertEquals(55, click.readInteger(), "read index back at the start");
    }

    @Test
    void clicksOnFurniGBuildDoesNotKnowAlwaysReachTheGame() {
        assertFalse(InGameSelector.blocksClick(InGameSelector.Target.MISSING));
        assertTrue(InGameSelector.blocksClick(InGameSelector.Target.FLOOR));
        assertTrue(InGameSelector.blocksClick(InGameSelector.Target.WALL));
        assertTrue(InGameSelector.blocksClick(InGameSelector.Target.WRONG_KIND));
    }

    @Test
    void eachScreenPicksOnlyItsKindOfFurni() {
        // a wall item hung over the floor catches the click on the furni behind it
        assertEquals(InGameSelector.Target.WRONG_KIND, InGameSelector.target(false, true, InGameSelector.Kinds.FLOOR));
        assertEquals(InGameSelector.Target.FLOOR, InGameSelector.target(true, false, InGameSelector.Kinds.FLOOR));
        assertEquals(InGameSelector.Target.WRONG_KIND, InGameSelector.target(true, false, InGameSelector.Kinds.WALL));
        assertEquals(InGameSelector.Target.WALL, InGameSelector.target(false, true, InGameSelector.Kinds.WALL));
        assertEquals(InGameSelector.Target.WALL, InGameSelector.target(false, true, InGameSelector.Kinds.BOTH));
        assertEquals(InGameSelector.Target.FLOOR, InGameSelector.target(true, false, InGameSelector.Kinds.BOTH));
        assertEquals(InGameSelector.Target.MISSING, InGameSelector.target(false, false, InGameSelector.Kinds.BOTH));
    }

    @Test
    void aFloorClickIsNeverTakenForAWallItemWithTheSameNumber() {
        java.util.function.IntPredicate wall = id -> id == 2147419724;
        // floor furni the app does not know: same number as a wall item, but the click was on the floor
        assertFalse(InGameSelector.isWall(false, false, 2147419724, wall));
        assertTrue(InGameSelector.isWall(false, false, -2147419724, wall));   // ClickFurni: wall items are negative
        assertTrue(InGameSelector.isWall(false, true, 2147419724, wall));     // a wall item packet
        assertFalse(InGameSelector.isWall(true, true, 2147419724, wall));     // known floor furni
    }
}
