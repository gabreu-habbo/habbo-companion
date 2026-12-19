package gbuild.move;

import gbuild.room.FloorFurni;
import gbuild.room.RoomModel;
import gbuild.room.WallFurni;
import gbuild.room.WallLocation;

import java.util.*;

/**
 * Turns one arrow press into the packets that move the selection. Pure: reads the room, sends nothing.
 * Floor furni move one stack at a time, bottom-first, so stacks keep their order; with a stack tile each furni keeps its exact height
 * (stack tile to the target, stack height = furni height, then the furni onto it).
 */
public final class MovePlanner {

    public record PacketStep(String name, List<Object> args) {}

    public record Plan(List<PacketStep> steps, Map<Integer, FloorFurni> floorTargets,
                       Map<Integer, WallLocation> wallTargets, String problem) {}

    private MovePlanner() {}

    /** Old behaviour: keep height whenever a stack tile is given, never check the way. */
    public static Plan plan(RoomModel room, Map<Integer, FloorFurni> plannedFloor, Map<Integer, WallLocation> plannedWall,
                            Set<Integer> floorIds, Set<Integer> wallIds, Direction d, int step, int stackTileId) {
        return plan(room, plannedFloor, plannedWall, floorIds, wallIds, d, step, stackTileId, stackTileId >= 0, true);
    }

    /**
     * @param keepHeight  move through the stack tile so each furni keeps its height (needs a stack tile)
     * @param passThrough allow landing on a tile where an unselected furni stands; off = stop the whole group
     */
    public static Plan plan(RoomModel room, Map<Integer, FloorFurni> plannedFloor, Map<Integer, WallLocation> plannedWall,
                            Set<Integer> floorIds, Set<Integer> wallIds, Direction d, int step, int stackTileId,
                            boolean keepHeight, boolean passThrough) {
        List<PacketStep> steps = new ArrayList<>();
        Map<Integer, FloorFurni> floorTargets = new LinkedHashMap<>();
        Map<Integer, WallLocation> wallTargets = new LinkedHashMap<>();

        List<FloorFurni> floor = new ArrayList<>();
        for (int id : floorIds) {
            if (id == stackTileId) continue;
            FloorFurni f = plannedFloor.containsKey(id) ? plannedFloor.get(id) : room.floor(id).orElse(null);
            if (f != null) floor.add(f);
        }
        // front first (so nothing lands on a selected furni that has not left yet), then one whole stack at a time
        // (wired stacks are never left half moved), bottom first on one tile
        floor.sort(Comparator.<FloorFurni>comparingInt(f -> -(f.x() * d.dx + f.y() * d.dy))
                .thenComparingInt(FloorFurni::x).thenComparingInt(FloorFurni::y)
                .thenComparingDouble(FloorFurni::z));

        for (FloorFurni f : floor) {
            int nx = f.x() + d.dx * step, ny = f.y() + d.dy * step;
            if (room.floorLevel(nx, ny) < 0) {
                return new Plan(List.of(), Map.of(), Map.of(),
                        "Um mobi sairia do quarto (para " + nx + "," + ny + "). Nada foi movido.");
            }
            if (!passThrough) {
                for (FloorFurni o : room.at(nx, ny)) {
                    if (!floorIds.contains(o.id()) && o.id() != stackTileId)
                        return new Plan(List.of(), Map.of(), Map.of(), "Tem mobi no caminho (em " + nx + "," + ny
                                + "). Nada foi movido. Ligue \"Atravessar mobis\" para passar por cima.");
                }
            }
            floorTargets.put(f.id(), f.at(nx, ny, f.z()));
        }
        boolean hasTile = stackTileId >= 0 && room.floor(stackTileId).isPresent();
        if (keepHeight && !hasTile && !floor.isEmpty())
            return new Plan(List.of(), Map.of(), Map.of(), "\"Manter altura\" precisa de uma lajota no quarto. "
                    + "Desligue \"Manter altura\" para mover sem ela (o mobi cai na altura do destino).");
        boolean useStackTile = keepHeight && hasTile;
        for (FloorFurni f : floor) {
            FloorFurni t = floorTargets.get(f.id());
            if (useStackTile) {
                steps.add(new PacketStep("MoveObject", List.of(stackTileId, t.x(), t.y(), 0)));
                steps.add(new PacketStep("SetCustomStackingHeight", List.of(stackTileId, (int) Math.round(t.z() * 100))));
            }
            steps.add(new PacketStep("MoveObject", List.of(f.id(), t.x(), t.y(), f.rot())));
        }
        if (useStackTile && !floor.isEmpty()) {          // the tile goes back where it was
            FloorFurni tile = room.floor(stackTileId).get();
            steps.add(new PacketStep("MoveObject", List.of(stackTileId, tile.x(), tile.y(), tile.rot())));
            steps.add(new PacketStep("SetCustomStackingHeight", List.of(stackTileId, 0)));
        }

        // walls: screen pixels; screen x grows with dx - dy, screen y with dx + dy
        int px = Integer.signum(d.dx - d.dy) * step, py = Integer.signum(d.dx + d.dy) * step;
        for (int id : wallIds) {
            WallLocation loc = plannedWall.containsKey(id) ? plannedWall.get(id)
                    : room.wall(id).map(WallFurni::loc).orElse(null);
            if (loc == null) continue;
            WallLocation t = loc.step(0, 0, px, py);
            wallTargets.put(id, t);
            steps.add(new PacketStep("MoveWallItem", List.of(id, t.format())));
        }
        return new Plan(steps, floorTargets, wallTargets, null);
    }
}
