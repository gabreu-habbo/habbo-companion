package gbuild.move;

import gbuild.room.FloorFurni;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.*;

class MoveEngineTest {

    private static MovePlanner.PacketStep s(String n, Object... a) { return new MovePlanner.PacketStep(n, List.of(a)); }

    private static MovePlanner.Plan plan(MovePlanner.PacketStep... st) {
        return new MovePlanner.Plan(List.of(st), Map.of(1, new FloorFurni(1, 10, 2, 2, 0.5, 0)), Map.of(), null);
    }

    @Test
    void sendsEveryStepInOrderWithAPauseAfterEach() {
        List<String> log = new ArrayList<>();
        MoveEngine e = new MoveEngine((n, a) -> log.add(n + a), ms -> log.add("wait " + ms), Runnable::run);
        e.submit(plan(s("MoveObject", 9, 1, 1, 0), s("SetCustomStackingHeight", 9, 50)));
        assertEquals(List.of("MoveObject[9, 1, 1, 0]", "wait " + MoveEngine.MOVE_DELAY_MS,
                "SetCustomStackingHeight[9, 50]", "wait " + MoveEngine.HEIGHT_DELAY_MS), log);
    }

    @Test
    void plannedPositionsLastUntilTheQueueIsDone() {
        List<Runnable> queued = new ArrayList<>();
        Executor later = queued::add;
        MoveEngine e = new MoveEngine((n, a) -> {}, ms -> {}, later);
        e.submit(plan(s("MoveObject", 1, 2, 2, 0)));
        assertEquals(0.5, e.plannedFloor().get(1).z(), 1e-9, "a second press must start from here");
        assertTrue(e.isOwnMove(1), "the click blocker must let our own move through");

        queued.forEach(Runnable::run);
        assertTrue(e.plannedFloor().isEmpty());
        assertFalse(e.isOwnMove(1));
    }

    @Test
    void aPlanWithAProblemSendsNothingAndReturnsTheReason() {
        List<String> log = new ArrayList<>();
        MoveEngine e = new MoveEngine((n, a) -> log.add(n), ms -> {}, Runnable::run);
        String why = e.submit(new MovePlanner.Plan(List.of(), Map.of(), Map.of(), "não dá"));
        assertEquals("não dá", why);
        assertTrue(log.isEmpty());
    }

    @Test
    void tellsWhenTheQueueIsEmptySoTheOutlineCanBeRepainted() {
        List<String> log = new ArrayList<>();
        MoveEngine e = new MoveEngine((n, a) -> log.add(n), ms -> {}, Runnable::run);
        e.setOnIdle(() -> log.add("idle"));
        e.submit(plan(s("MoveObject", 1, 2, 2, 0)));
        assertEquals(List.of("MoveObject", "idle"), log);
    }

    @Test
    void onDoneRunsAfterLastStep() {
        List<String> log = new ArrayList<>();
        MoveEngine e = new MoveEngine((n, a) -> log.add(n), ms -> {}, Runnable::run);
        e.submit(plan(s("MoveObject", 9, 1, 1, 0), s("MoveObject", 1, 2, 2, 0)), () -> log.add("done"));
        assertEquals(List.of("MoveObject", "MoveObject", "done"), log);
    }

    @Test
    void onDoneRunsForAnEmptyPlanButNotForAProblem() {
        List<String> log = new ArrayList<>();
        MoveEngine e = new MoveEngine((n, a) -> log.add(n), ms -> {}, Runnable::run);
        e.submit(new MovePlanner.Plan(List.of(), Map.of(), Map.of(), null), () -> log.add("empty done"));
        assertEquals("x", e.submit(new MovePlanner.Plan(List.of(), Map.of(), Map.of(), "x"), () -> log.add("never")));
        assertEquals(List.of("empty done"), log);
    }

    @Test
    void picksUpFloorAndWallFurniPacedLikeMoves() {
        List<String> log = new ArrayList<>();
        MoveEngine e = new MoveEngine((n, a) -> log.add(n + a), ms -> log.add("wait " + ms), Runnable::run);
        e.submitPickups(List.of(5), List.of(8), () -> log.add("done"));
        assertEquals(List.of("PickupObject[2, 5]", "wait " + MoveEngine.MOVE_DELAY_MS,
                "PickupObject[1, 8]", "wait " + MoveEngine.MOVE_DELAY_MS, "done"), log);
    }
}
