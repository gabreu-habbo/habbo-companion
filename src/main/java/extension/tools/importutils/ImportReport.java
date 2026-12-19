package extension.tools.importutils;

import java.util.List;

/**
 * How an import ended: furni placed, wireds saved, what went wrong (empty when all went well),
 * and the real ids of the furni it placed (for undo).
 */
public record ImportReport(int placed, int wireds, List<String> failures, List<Integer> placedIds) {
    public ImportReport {
        failures = List.copyOf(failures);
        placedIds = List.copyOf(placedIds);
    }
}
