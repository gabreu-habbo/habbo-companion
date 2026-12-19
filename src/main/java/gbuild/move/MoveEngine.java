package gbuild.move;

import gbuild.room.FloorFurni;
import gbuild.room.WallLocation;

import java.util.*;
import java.util.concurrent.Executor;
import java.util.function.LongConsumer;

/**
 * Sends planned steps to the server one by one with a pause after each (not faster than a person dragging furni).
 * While steps are pending, the planned positions are what the next press starts from.
 */
public class MoveEngine {

    public static final long MOVE_DELAY_MS = 70, HEIGHT_DELAY_MS = 45;

    public interface Sender { void send(String name, List<Object> args); }

    private final Sender sender;
    private final LongConsumer sleeper;
    private final Executor executor;
    private final Map<Integer, FloorFurni> plannedFloor = new HashMap<>();
    private final Map<Integer, WallLocation> plannedWall = new HashMap<>();
    private final Set<Integer> own = new HashSet<>();
    private int pending = 0;
    private volatile Runnable onIdle = () -> {};

    public MoveEngine(Sender sender, LongConsumer sleeper, Executor executor) {
        this.sender = sender;
        this.sleeper = sleeper;
        this.executor = executor;
    }

    /** Queues the plan; returns its problem (and sends nothing) if it has one. */
    public String submit(MovePlanner.Plan p) {
        return submit(p, () -> {});
    }

    /** As {@link #submit(MovePlanner.Plan)}; {@code onDone} runs on the sending thread after this plan's last step. */
    public String submit(MovePlanner.Plan p, Runnable onDone) {
        if (p.problem() != null) return p.problem();
        if (p.steps().isEmpty()) { onDone.run(); return null; }
        synchronized (this) {
            plannedFloor.putAll(p.floorTargets());
            plannedWall.putAll(p.wallTargets());
            for (MovePlanner.PacketStep s : p.steps()) own.add((Integer) s.args().get(0));
            pending++;
        }
        executor.execute(() -> {
            try {
                for (MovePlanner.PacketStep s : p.steps()) {
                    sender.send(s.name(), s.args());
                    sleeper.accept(s.name().equals("SetCustomStackingHeight") ? HEIGHT_DELAY_MS : MOVE_DELAY_MS);
                }
            } finally {
                boolean idle;
                synchronized (this) {
                    idle = --pending == 0;
                    if (idle) { plannedFloor.clear(); plannedWall.clear(); own.clear(); }
                }
                if (idle) onIdle.run();
                onDone.run();
            }
        });
        return null;
    }

    /** Picks these floor furni up (PickupObject [2, id]), paced like moves; {@code onDone} runs after the last one. */
    public void submitPickups(List<Integer> ids, Runnable onDone) { submitPickups(ids, List.of(), onDone); }

    /** Picks floor (PickupObject [2, id]) then wall furni ([1, id]) up, paced like moves; then {@code onDone}. */
    public void submitPickups(List<Integer> floor, List<Integer> wall, Runnable onDone) {
        synchronized (this) { pending++; }
        executor.execute(() -> {
            try {
                for (int id : floor) {
                    sender.send("PickupObject", List.of(2, id));
                    sleeper.accept(MOVE_DELAY_MS);
                }
                for (int id : wall) {
                    sender.send("PickupObject", List.of(1, id));
                    sleeper.accept(MOVE_DELAY_MS);
                }
            } finally {
                boolean idle;
                synchronized (this) {
                    idle = --pending == 0;
                    if (idle) { plannedFloor.clear(); plannedWall.clear(); own.clear(); }
                }
                if (idle) onIdle.run();
                onDone.run();
            }
        });
    }

    /** Runs on the sending thread once every queued step has gone out. */
    public void setOnIdle(Runnable r) { onIdle = r; }

    public synchronized Map<Integer, FloorFurni> plannedFloor() { return new HashMap<>(plannedFloor); }
    public synchronized Map<Integer, WallLocation> plannedWall() { return new HashMap<>(plannedWall); }
    /** True while this furni is being moved by us (the click blocker must not stop it). */
    public synchronized boolean isOwnMove(int id) { return own.contains(id); }
}
