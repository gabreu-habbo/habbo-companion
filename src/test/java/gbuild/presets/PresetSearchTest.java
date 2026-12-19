package gbuild.presets;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PresetSearchTest {

    static final List<String> ALL = List.of("Pack do Fogo", "QG - Natal", "Casa de Natal 2", "Labirinto Água");

    @Test
    void emptySearchKeepsEverything() {
        assertEquals(ALL, PresetSearch.filter(ALL, ""));
        assertEquals(ALL, PresetSearch.filter(ALL, "   "));
        assertEquals(ALL, PresetSearch.filter(ALL, null));
    }

    @Test
    void ignoresCaseAndAccents() {
        assertEquals(List.of("QG - Natal", "Casa de Natal 2"), PresetSearch.filter(ALL, "NATAL"));
        assertEquals(List.of("Labirinto Água"), PresetSearch.filter(ALL, "agua"));
    }

    @Test
    void everyWordMustMatchInAnyOrder() {
        assertEquals(List.of("Casa de Natal 2"), PresetSearch.filter(ALL, "natal casa"));
        assertEquals(List.of(), PresetSearch.filter(ALL, "natal fogo"));
    }
}
