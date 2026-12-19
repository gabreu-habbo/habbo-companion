package gbuild.move;

import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;

import java.util.*;

/**
 * Turns one up/down press into packets: for each furni the stack tile goes under it, takes the new height and the furni
 * is moved onto it (same tile, same rotation); then the tile goes back. Heights in hundredths (stack tile precision).
 * All or nothing: if any furni would leave 0..MAX, nothing moves.
 */
public final class HeightPlanner {

    public static final double MAX_Z = 40.0;

    private HeightPlanner() {}

    public static MovePlanner.Plan plan(RoomModel room, Map<Integer, FloorFurni> planned, Set<Integer> floorIds,
                                        int deltaHundredths, int stackTileId) {
        Optional<FloorFurni> tile = room.floor(stackTileId);
        if (stackTileId < 0 || tile.isEmpty())
            return problem("Para subir ou descer, ponha uma lajota em qualquer lugar do quarto.");

        List<FloorFurni> floor = new ArrayList<>();
        for (int id : floorIds) {
            if (id == stackTileId) continue;
            FloorFurni f = planned.containsKey(id) ? planned.get(id) : room.floor(id).orElse(null);
            if (f != null) floor.add(f);
        }
        if (floor.isEmpty()) return new MovePlanner.Plan(List.of(), Map.of(), Map.of(), null);
        floor.sort(Comparator.comparingDouble(FloorFurni::z));
        if (deltaHundredths > 0) Collections.reverse(floor);      // going up: top first

        Map<Integer, FloorFurni> targets = new LinkedHashMap<>();
        List<MovePlanner.PacketStep> steps = new ArrayList<>();
        for (FloorFurni f : floor) {
            int h = (int) Math.round(f.z() * 100) + deltaHundredths;
            double nz = h / 100.0;
            if (nz < room.floorLevel(f.x(), f.y()) - 1e-9)
                return problem("Um mobi ficaria abaixo do chão. Nada foi movido.");
            if (nz > MAX_Z + 1e-9)
                return problem("Um mobi passaria da altura máxima (" + (int) MAX_Z + "). Nada foi movido.");
            targets.put(f.id(), f.at(f.x(), f.y(), nz));
            steps.add(step("MoveObject", stackTileId, f.x(), f.y(), 0));
            steps.add(step("SetCustomStackingHeight", stackTileId, h));
            steps.add(step("MoveObject", f.id(), f.x(), f.y(), f.rot()));
        }
        FloorFurni t = tile.get();
        steps.add(step("MoveObject", stackTileId, t.x(), t.y(), t.rot()));
        steps.add(step("SetCustomStackingHeight", stackTileId, 0));
        return new MovePlanner.Plan(steps, targets, Map.of(), null);
    }

    private static MovePlanner.PacketStep step(String name, Object... args) { return new MovePlanner.PacketStep(name, List.of(args)); }

    private static MovePlanner.Plan problem(String why) { return new MovePlanner.Plan(List.of(), Map.of(), Map.of(), why); }
}
