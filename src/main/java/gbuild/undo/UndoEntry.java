package gbuild.undo;

import gbuild.room.FloorFurni;

import java.util.List;

/** One real action in the room that can be undone: where each furni was before it, and furni it put in the room. */
public record UndoEntry(String label, List<FloorFurni> before, List<Integer> placed) {
    public UndoEntry {
        before = List.copyOf(before);
        placed = List.copyOf(placed);
    }

    public UndoEntry(String label, List<FloorFurni> before) {
        this(label, before, List.of());
    }
}
