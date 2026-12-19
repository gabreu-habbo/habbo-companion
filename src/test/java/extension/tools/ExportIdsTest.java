package extension.tools;

import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.furni.PresetFurni;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ExportIdsTest {

    final FakePresetHost h = new FakePresetHost();
    final GPresetExporter exporter;
    final List<PresetConfig> done = new ArrayList<>();
    final List<String> failed = new ArrayList<>();

    ExportIdsTest() {
        h.chatCommands = false;
        h.furniData = RoomFixture.furnidata("chair", "table", "wf_act_toggle_state");
        exporter = new GPresetExporter(h);
        h.exporter = exporter;
        RoomFixture.load(h, 20, 20,
                RoomFixture.item(11, 1, 10, 5, 0.0, 0),
                RoomFixture.item(12, 2, 11, 7, 1.5, 2),
                RoomFixture.item(13, 3, 12, 5, 0.0, 0));
    }

    @Test
    void plainFurniBecomeAConfigWithoutAFile() {
        exporter.exportIds(List.of(11, 12), done::add, failed::add);
        assertEquals(List.of(), failed);
        assertEquals(1, done.size());
        PresetConfig c = done.get(0);
        assertEquals(2, c.getFurniture().size());
        PresetFurni a = c.getFurniture().stream().filter(f -> f.getClassName().equals("chair")).findFirst().orElseThrow();
        PresetFurni b = c.getFurniture().stream().filter(f -> f.getClassName().equals("table")).findFirst().orElseThrow();
        assertEquals(0, a.getLocation().getX()); assertEquals(0, a.getLocation().getY());
        assertEquals(1, b.getLocation().getX()); assertEquals(2, b.getLocation().getY());
        assertEquals(2, b.getRotation());
        assertEquals(11, c.getSourceIds().get(a.getFurniId()));
        assertEquals(12, c.getSourceIds().get(b.getFurniId()));
        assertTrue(h.toServer.isEmpty(), "nothing to fetch: no packet");
    }

    @Test
    void linksToFurniOutsideTheScopeKeepTheRealId() {
        exporter.cacheWiredConfig(new extension.tools.presetconfig.wired.PresetWiredEffect(13, new ArrayList<>(List.of(0)), "",
                new ArrayList<>(List.of(11, 12, 555)), new ArrayList<>(), 0, new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
        exporter.exportIds(List.of(11, 13), done::add, failed::add);
        assertEquals(List.of(), failed);
        PresetConfig c = done.get(0);
        int chair = c.getFurniture().stream().filter(f -> f.getClassName().equals("chair")).findFirst().orElseThrow().getFurniId();
        assertEquals(List.of(chair, 12), c.getPresetWireds().getEffects().get(0).getItems(), "12 is in the room: kept; 555 is not");
        assertEquals(java.util.Set.of(12), c.getExternalIds());
    }

    @Test
    void presetExportDropsOutsideLinksAndKeepsTheCorner() {
        exporter.cacheWiredConfig(new extension.tools.presetconfig.wired.PresetWiredEffect(13, new ArrayList<>(List.of(0)), "",
                new ArrayList<>(List.of(11, 12)), new ArrayList<>(), 0, new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
        exporter.exportIds(List.of(11, 13), false, done::add, failed::add);
        PresetConfig c = done.get(0);
        assertEquals(1, c.getPresetWireds().getEffects().get(0).getItems().size());
        assertEquals(java.util.Set.of(), c.getExternalIds());
        assertEquals(10, c.getOrigin().getX());
        assertEquals(5, c.getOrigin().getY());
    }

    @Test
    void uncachedWiredIsOpenedOnce() throws Exception {
        exporter.exportIds(List.of(11, 13), done::add, failed::add);
        long end = System.currentTimeMillis() + 2000;
        while (System.currentTimeMillis() < end && RoomFixture.names(h.toServer).stream().noneMatch(n -> n.equals("Open")))
            Thread.sleep(20);
        List<String> names = RoomFixture.names(h.toServer);
        assertEquals(1, names.stream().filter(n -> n.equals("Open")).count(), names.toString());
        assertTrue(done.isEmpty(), "waits for the wired config");
        exporter.reset();
    }
}
