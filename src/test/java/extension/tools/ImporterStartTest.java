package extension.tools;

import extension.tools.importutils.ImportListener;
import extension.tools.importutils.ImportReport;
import extension.tools.postconfig.ItemSource;
import extension.tools.postconfig.PostConfig;
import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.furni.PresetFurni;
import extension.tools.presetconfig.wired.PresetWireds;
import gearth.extensions.parsers.HPoint;
import gearth.protocol.HPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ImporterStartTest {

    final FakePresetHost h = new FakePresetHost();
    final GPresetImporter importer;
    final List<String> stages = Collections.synchronizedList(new ArrayList<>());
    final List<ImportReport> reports = Collections.synchronizedList(new ArrayList<>());

    ImporterStartTest() {
        h.chatCommands = false;
        h.furniData = RoomFixture.furnidata("hc_rllr", "tile_stackmagic", "chair", "wf_trg_says_something");
        h.exporter = new GPresetExporter(h);
        importer = new GPresetImporter(h);
        RoomFixture.load(h, 40, 40, RoomFixture.item(500, 2, 1, 1, 0.0, 0));
        h.stackTile = h.floor.furniFromId(500);
        RoomFixture.rights(h);
    }

    static PresetConfig of(String cls, int n) {
        List<PresetFurni> furni = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            PresetFurni f = new PresetFurni(i, cls, new HPoint(i - 1, 0, 0), 0, null);
            f.setFurniName(cls + "-" + i); // the exporter names every furni
            furni.add(f);
        }
        return new PresetConfig(furni,
                new PresetWireds(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                        new ArrayList<>(), new HashMap<>()),
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    }

    static PostConfig source(ItemSource s) {
        PostConfig p = new PostConfig();
        p.setItemSource(s);
        return p;
    }

    final ImportListener listener = new ImportListener() {
        @Override public void progress(String stage, int done, int total) { stages.add(stage + " " + done + "/" + total); }
        @Override public void finished(ImportReport r) { reports.add(r); }
    };

    List<HPacket> placements() {
        List<HPacket> out = new ArrayList<>();
        for (HPacket p : new ArrayList<>(h.toServer)) if ("PlaceObject".equals(p.packetIncompleteIdentifier())) out.add(p);
        return out;
    }

    void waitFor(java.util.function.BooleanSupplier c) throws InterruptedException {
        long end = System.currentTimeMillis() + 3000;
        while (!c.getAsBoolean() && System.currentTimeMillis() < end) Thread.sleep(20);
    }

    String firstPlacement() throws InterruptedException {
        waitFor(() -> !placements().isEmpty());
        HPacket first = placements().get(0);
        first.resetReadIndex();
        return first.readString();
    }

    @Test
    void startPlacesWithoutChatSteps() throws Exception {
        RoomFixture.inventory(h, new int[]{77, 1});
        assertNull(importer.start(of("hc_rllr", 1), new HPoint(20, 20), new HPoint(30, 30), new HPoint(25, 10),
                source(ItemSource.ONLY_INVENTORY), true, listener));
        assertEquals("-77 20 20 0", firstPlacement());
        assertEquals("PlaceObject", h.toServer.get(0).packetIncompleteIdentifier());
        assertTrue(h.whispers.stream().noneMatch(w -> w.contains("Select")), h.whispers.toString());
        waitFor(() -> !stages.isEmpty()); // progress comes after the drop's pause
        assertTrue(stages.stream().anyMatch(s -> s.startsWith("Colocando 1/1")), stages.toString());
        importer.stop();
    }

    @Test
    void stackablesDropAtTheGivenStackSpot() throws Exception {
        RoomFixture.inventory(h, new int[]{88, 3});
        assertNull(importer.start(of("chair", 1), new HPoint(20, 20), new HPoint(30, 30), new HPoint(25, 10),
                source(ItemSource.ONLY_INVENTORY), true, listener));
        assertEquals("-88 25 10 0", firstPlacement());
        importer.stop();
    }

    /** The packets that place and lift: "MoveObject id x y rot", "SetCustomStackingHeight id h", "PlaceObject text". */
    List<String> drops() {
        List<String> out = new ArrayList<>();
        for (HPacket p : new ArrayList<>(h.toServer)) {
            String n = p.packetIncompleteIdentifier();
            p.resetReadIndex();
            switch (n) {
                case "MoveObject" -> out.add(n + " " + p.readInteger() + " " + p.readInteger() + " " + p.readInteger() + " " + p.readInteger());
                case "SetCustomStackingHeight" -> out.add(n + " " + p.readInteger() + " " + p.readInteger());
                case "PlaceObject" -> out.add(n + " " + p.readString());
                default -> { }
            }
            p.resetReadIndex();
        }
        return out;
    }

    @Test
    void stackablesAllLandOnTheStackTileAtOneHeight() throws Exception {
        RoomFixture.inventory(h, new int[]{88, 3}, new int[]{90, 4});
        PresetConfig c = of("wf_trg_says_something", 1);
        PresetFurni chair = new PresetFurni(2, "chair", new HPoint(1, 0, 0), 0, null);
        chair.setFurniName("chair-2");
        c.getFurniture().add(chair);
        assertNull(importer.start(c, new HPoint(20, 20), new HPoint(30, 30), new HPoint(25, 10),
                source(ItemSource.ONLY_INVENTORY), true, listener));
        waitFor(() -> drops().stream().filter(d -> d.startsWith("PlaceObject")).count() == 2);
        importer.stop();
        // the tile goes to the spot at floor height; everything else first; the trigger on its own square, same height
        assertEquals(List.of("MoveObject 500 25 10 0", "SetCustomStackingHeight 500 0", "PlaceObject -88 25 10 0",
                "MoveObject 500 26 10 0", "SetCustomStackingHeight 500 0", "PlaceObject -90 26 10 0"), drops());
    }

    @Test
    void stopSendsNothingMore() throws Exception {
        RoomFixture.inventory(h, new int[]{77, 1}, new int[]{78, 1}, new int[]{79, 1});
        int[] calls = {0};
        ImportListener stopper = new ImportListener() {
            @Override public void progress(String stage, int done, int total) { if (calls[0]++ == 0) importer.stop(); }
            @Override public void finished(ImportReport r) { }
        };
        assertNull(importer.start(of("hc_rllr", 3), new HPoint(20, 20), new HPoint(30, 30), new HPoint(25, 10),
                source(ItemSource.ONLY_INVENTORY), true, stopper));
        Thread.sleep(800);
        assertEquals(1, placements().size());
    }

    @Test
    void missingItemsRefuseToStart() {
        RoomFixture.inventory(h);
        String why = importer.start(of("hc_rllr", 1), new HPoint(20, 20), new HPoint(30, 30), new HPoint(25, 10),
                source(ItemSource.ONLY_INVENTORY), true, listener);
        assertNotNull(why);
        assertTrue(why.contains("hc_rllr × 1"), why);
        assertTrue(h.toServer.isEmpty(), h.toServer.toString());
    }
}
