package extension.tools;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class VariableIdsTest {

    @Test
    void waitsOnlyForVariablesNotYetKnown() {
        assertEquals(List.of("7", "9"), GPresetImporter.variablesToWaitFor(List.of("s7-2", "5", "9"), Set.of("5")));
    }

    @Test
    void listCanBeChangedForTheNextWired() {
        // the next wired clears it and the variables packet removes from it: a read-only list crashed the import
        List<String> ids = GPresetImporter.variablesToWaitFor(List.of("1", "2"), Set.of());
        ids.remove("1");
        ids.clear();
        ids.addAll(List.of("3"));
        assertEquals(List.of("3"), ids);
    }
}
