package gbuild.wall;

import gbuild.move.MoveEngine;
import gbuild.room.RoomModel;
import gbuild.room.WallFurni;
import gbuild.room.WallLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class WallMoverTest {

    final RoomModel room = new RoomModel();
    final List<String> sent = new ArrayList<>();
    final MoveEngine engine = new MoveEngine((name, args) -> sent.add(name + " " + args), ms -> {}, Runnable::run);
    final WallMover walls = new WallMover(room, engine);
    final WallLocation start = WallLocation.parse(":w=2,0 l=10,20 l");

    WallMoverTest() {
        room.setFloorPlan("0000\r0000\r");
        room.putWall(new WallFurni(5, 9, start));
    }

    @Test
    void arrowRecordsAndUndoRestores() {
        assertNull(walls.nudge(Set.of(5), 0, 0, 1, 0));
        assertEquals(1, sent.size());
        assertEquals(1, walls.undoCount());
        assertNull(walls.undo());
        assertEquals("MoveWallItem [5, " + start.format() + "]", sent.get(1));
        assertEquals(0, walls.undoCount());
        assertEquals(WallMover.NOTHING, walls.undo());
    }

    @Test
    void keepsTenSteps() {
        for (int i = 0; i < 12; i++) walls.nudge(Set.of(5), 0, 0, 1, 0);
        assertEquals(10, walls.undoCount());
    }

    @Test
    void needsAWallSelection() {
        assertEquals(WallMover.SELECT_FIRST, walls.nudge(Set.of(), 1, 0, 0, 0));
        assertTrue(sent.isEmpty());
    }

    @Test
    void locationArrowsChangeOneAxisOfTheSquareLikeBuildTools() {
        assertNull(walls.nudge(Set.of(5), 1, 0, 0, 0));
        assertEquals("MoveWallItem [5, :w=3,0 l=10,20 l]", sent.get(0));
        assertNull(walls.nudge(Set.of(5), 0, 3, 0, 0));
        assertEquals("MoveWallItem [5, :w=2,3 l=10,20 l]", sent.get(1));   // from where the room says it is (no echo here)
    }

    @Test
    void offsetArrowsOnlyMoveThePixels() {
        assertNull(walls.nudge(Set.of(5), 0, 0, 0, -9));
        assertEquals("MoveWallItem [5, :w=2,0 l=10,11 l]", sent.get(0));
    }

    @Test
    void sideSwitchesWallAndSkipsItemsAlreadyThere() {
        room.putWall(new WallFurni(6, 9, WallLocation.parse(":w=0,3 l=4,8 r")));
        assertNull(walls.side(Set.of(5, 6), false));
        assertEquals(List.of("MoveWallItem [5, :w=2,0 l=10,20 r]"), sent);
        assertNull(walls.undo());
        assertEquals("MoveWallItem [5, " + start.format() + "]", sent.get(1));
    }

    @Test
    void positionOfTheChosenItemCanBeAppliedToOthersAndUndone() {
        WallLocation other = WallLocation.parse(":w=0,3 l=4,8 r");
        room.putWall(new WallFurni(6, 9, other));
        assertEquals(start, walls.position(Set.of(5)));
        assertNull(walls.position(Set.of()));

        assertNull(walls.placeAt(Set.of(6), start));
        assertEquals(List.of("MoveWallItem [6, " + start.format() + "]"), sent);
        assertEquals(1, walls.undoCount());
        assertNull(walls.undo());
        assertEquals("MoveWallItem [6, " + other.format() + "]", sent.get(1));
        assertEquals(WallMover.SELECT_FIRST, walls.placeAt(Set.of(), start));
    }

    @Test
    void lineUpMovesOnlyWhatChangesAsOneUndoStep() {
        room.putWall(new WallFurni(6, 9, WallLocation.parse(":w=2,4 l=0,20 l")));
        // 5 is further right on screen ((2-0)*32+10) than 6 ((2-4)*32): 6 stays, 5 goes right after it
        assertNull(walls.lineUp(Set.of(5, 6), id -> new int[]{0, 30}, 2));
        assertEquals(List.of("MoveWallItem [5, :w=2,3 l=0,20 l]"), sent);
        assertEquals(1, walls.undoCount());
    }

    @Test
    void lineUpSaysSoWhenTheyAreAlreadySideBySide() {
        room.putWall(new WallFurni(6, 9, WallLocation.parse(":w=2,4 l=0,20 l")));
        room.putWall(new WallFurni(7, 9, WallLocation.parse(":w=2,3 l=0,20 l")));
        assertEquals(WallMover.ALREADY_IN_ROW, walls.lineUp(Set.of(6, 7), id -> new int[]{0, 30}, 2));
        assertEquals(List.of(), sent);
        assertEquals(0, walls.undoCount());
    }

    @Test
    void lineUpNeedsTwo() {
        assertEquals(WallMover.TWO_FOR_ROW, walls.lineUp(Set.of(5), id -> new int[]{0, 30}, 2));
    }

    @Test
    void theShownPositionIsTheLowestIdsAndSaysWhichOne() {
        room.putWall(new WallFurni(3, 9, WallLocation.parse(":w=1,1 l=0,0 r")));
        assertEquals(3, walls.shownId(Set.of(5, 3)));
        assertEquals(":w=1,1 l=0,0 r", walls.position(Set.of(5, 3)).format());
        assertEquals(-1, walls.shownId(Set.of()));
    }
}
