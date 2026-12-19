package gbuild.presets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class GPresetsImportTest {

    @TempDir Path extensions;

    private Path ours() throws Exception {
        return Files.createDirectories(extensions.resolve("G-Build_1.0.0/extension/presets"));
    }

    private Path theirs() throws Exception {
        return Files.createDirectories(extensions.resolve("G-Presets - Building & Wired Presets_1.2.13/extension/presets"));
    }

    @Test
    void findsTheGPresetsFolderNextToGBuild() throws Exception {
        Path from = theirs();
        assertEquals(from, GPresetsImport.find(ours()).orElseThrow());
    }

    @Test
    void noGPresetsInstalledFindsNothing() throws Exception {
        assertTrue(GPresetsImport.find(ours()).isEmpty());
    }

    @Test
    void theInstalledAppFindsGPresetsAndGBuildInAGEarthInDownloads(@TempDir Path home) throws Exception {
        Path ours = Files.createDirectories(home.resolve("AppData/Roaming/Habbo Companion/presets"));
        Path ext = home.resolve("Downloads/G-Earth-windows-x64/Extensions");
        Path gp = Files.createDirectories(ext.resolve("G-Presets - Building & Wired Presets_1.2.13/extension/presets"));
        Path gb = Files.createDirectories(ext.resolve("G-Build_1.0.0/extension/presets"));
        Files.createDirectories(ext.resolve("Outra_1.0/extension/presets"));
        assertEquals(java.util.Set.of(gb, gp),
                java.util.Set.copyOf(GPresetsImport.findAll(ours, java.util.List.of(home.resolve("Downloads")))));
    }

    @Test
    void aGEarthTwoFoldersDownIsFoundToo(@TempDir Path home) throws Exception {
        Path ours = Files.createDirectories(home.resolve("data/presets"));
        Path gp = Files.createDirectories(home.resolve("Downloads/amigos/G-Earth/Extensions/G-Presets_1.0/extension/presets"));
        assertEquals(java.util.List.of(gp), GPresetsImport.findAll(ours, java.util.List.of(home.resolve("Downloads"))));
    }

    @Test
    void neverImportsFromItsOwnFolderOrAMissingPlace(@TempDir Path home) throws Exception {
        Path ours = Files.createDirectories(home.resolve("Downloads/G-Earth/Extensions/G-Build_1.0.0/extension/presets"));
        assertEquals(java.util.List.of(),
                GPresetsImport.findAll(ours, java.util.List.of(home.resolve("Downloads"), home.resolve("nao-existe"))));
    }

    @Test
    void copiesNewPresetsAndKeepsOnesWeAlreadyHave() throws Exception {
        Path from = theirs(), to = ours();
        Files.writeString(from.resolve("casa.json"), "{\"a\":1}");
        Files.writeString(from.resolve("ponte.json"), "{\"b\":2}");
        Files.writeString(from.resolve("notas.txt"), "not a preset");
        Files.writeString(to.resolve("ponte.json"), "{\"mine\":true}");

        GPresetsImport.Result r = GPresetsImport.copy(from, to);

        assertEquals(1, r.copied());
        assertEquals(1, r.skipped());
        assertEquals("{\"a\":1}", Files.readString(to.resolve("casa.json")));
        assertEquals("{\"mine\":true}", Files.readString(to.resolve("ponte.json")), "an existing preset is never overwritten");
        assertFalse(Files.exists(to.resolve("notas.txt")));
    }
}
