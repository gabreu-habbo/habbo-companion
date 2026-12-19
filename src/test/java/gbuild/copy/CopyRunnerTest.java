package gbuild.copy;

import extension.tools.FakePresetHost;
import extension.tools.GPresetExporter;
import extension.tools.GPresetImporter;
import extension.tools.RoomFixture;
import extension.tools.postconfig.ItemSource;
import extension.tools.presetconfig.wired.PresetWiredSelector;
import gbuild.ghost.GhostController;
import gbuild.ghost.GhostMode;
import gbuild.move.MoveEngine;
import gbuild.move.StackTiles;
import gbuild.room.FloorFurni;
import gbuild.room.FloorItemCache;
import gbuild.room.RoomModel;
import gbuild.selection.Selection;
import gearth.extensions.parsers.HFloorItem;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** A copy on the G-Presets engine with a fake server: furni 1 and 2 (chairs) and wired 3, all selected. */
class CopyRunnerTest {

    static final int TILE = 100;
    final RoomModel room = new RoomModel();
    final FloorItemCache cache = new FloorItemCache();
    final Selection selection = new Selection();
    final List<String> log = new CopyOnWriteArrayList<>(), status = new CopyOnWriteArrayList<>();
    final MoveEngine engine = new MoveEngine((name, args) -> {}, ms -> {}, Runnable::run);
    final GhostController ghost;

    final FakePresetHost h = new FakePresetHost();
    final GPresetImporter importer;
    final CopyRunner runner;
    final Map<Integer, Integer> invType = Map.of(77, 5, 78, 5, 79, 6);
    final AtomicInteger nextId = new AtomicInteger(900);

    CopyRunnerTest() {
        room.setFloorPlan("0000\r0000\r");
        put(1, 5, 0, 0, 0.0);
        put(2, 5, 3, 0, 1.0);
        put(3, 6, 1, 0, 0.0);
        room.putFloor(new FloorFurni(TILE, StackTiles.SMALL, 0, 1, 0, 0));
        selection.set(Set.of(1, 2, 3), Set.of());
        ghost = new GhostController(room, cache, selection, engine, p -> {}, log::add, (ms, r) -> r.run(), () -> {});

        h.chatCommands = false;
        h.furniData = RoomFixture.furnidata("a", "b", "c", "d", "chair", "wf_slc_furni_area");
        h.exporter = new GPresetExporter(h);
        importer = new GPresetImporter(h);
        RoomFixture.load(h, 4, 2,
                RoomFixture.item(1, 5, 0, 0, 0.0, 0),
                RoomFixture.item(2, 5, 3, 0, 1.0, 0),
                RoomFixture.item(3, 6, 1, 0, 0.0, 0),
                RoomFixture.item(TILE, 7, 0, 1, 0.0, 0));
        h.stackTile = h.floor.furniFromId(TILE);
        RoomFixture.rights(h);
        RoomFixture.inventory(h, new int[]{77, 5}, new int[]{78, 5}, new int[]{79, 6});
        h.exporter.cacheWiredConfig(new PresetWiredSelector(3, new ArrayList<>(List.of(0, 0, 2, 2)), "", new ArrayList<>(),
                new ArrayList<>(), false, false, new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
        h.onSend = this::server;
        runner = new CopyRunner(h, h.exporter, importer, room);
    }

    void put(int id, int type, int x, int y, double z) {
        room.putFloor(new FloorFurni(id, type, x, y, z, 0));
        room.putSizeZ(id, 0.5);
        cache.put(RoomFixture.item(id, type, x, y, z, 0));
    }

    /** The fake server: a placed item appears; a wired save is confirmed. */
    void server(HPacket p) {
        String n = p.packetIncompleteIdentifier();
        p.resetReadIndex();
        if (n.equals("PlaceObject")) {
            String[] a = p.readString().split(" ");
            int inv = -Integer.parseInt(a[0]);
            HFloorItem f = RoomFixture.item(nextId.getAndIncrement(), invType.get(inv),
                    Integer.parseInt(a[1]), Integer.parseInt(a[2]), 0.0, Integer.parseInt(a[3]));
            h.feed(HMessage.Direction.TOCLIENT, "ObjectAdd", objectAdd(f));
        } else if (n.startsWith("Update")) {
            h.feed(HMessage.Direction.TOCLIENT, "WiredSaveSuccess", new HPacket(0));
        }
        p.resetReadIndex();
    }

    static HPacket objectAdd(HFloorItem f) {
        HPacket p = new HPacket(0);
        f.appendToPacket(p);
        p.appendString(f.getOwnerName());
        p.resetReadIndex();
        return p;
    }

    void runToEnd() throws InterruptedException {
        long end = System.currentTimeMillis() + 20000;
        while (System.currentTimeMillis() < end
                && status.stream().noneMatch(s -> s.startsWith("Cópia ") || s.startsWith("Preset "))) Thread.sleep(50);
        Thread.sleep(100);
    }

    String copyMode() {
        assertNull(ghost.confirm());
        ghost.setMode(GhostMode.COPY);
        return null;
    }

    @Test
    void refusesInMoveMode() {
        ghost.confirm();
        assertEquals("Ative o fantasma no modo Copiar primeiro.", runner.start(ghost, ItemSource.ONLY_INVENTORY, false, status::add));
        assertTrue(h.toServer.isEmpty());
    }

    @Test
    void refusesWhenAllRed() {
        ghost.confirm();
        ghost.setMode(GhostMode.COPY);
        for (int i = 0; i < 4; i++) ghost.move(gbuild.move.Direction.DOWN_RIGHT, 1); // off the floor: all red
        assertEquals("Nenhuma peça para copiar (todas vermelhas).", runner.start(ghost, ItemSource.ONLY_INVENTORY, false, status::add));
        assertTrue(h.toServer.isEmpty());
    }

    @Test
    void originalsAreNeverMoved() throws Exception {
        copyMode();
        assertNull(runner.start(ghost, ItemSource.ONLY_INVENTORY, false, status::add));
        runToEnd();
        assertTrue(status.stream().anyMatch(s -> s.startsWith("Cópia pronta")), status.toString());
        for (HPacket p : h.toServer) {
            String n = p.packetIncompleteIdentifier();
            if (!(n.equals("MoveObject") || n.equals("PickupObject") || n.startsWith("Update") || n.equals("UseFurniture")
                    || n.equals("SetCustomStackingHeight"))) continue;
            p.resetReadIndex();
            int first = p.readInteger();
            int id = n.equals("PickupObject") ? p.readInteger() : first;
            assertFalse(Set.of(1, 2, 3).contains(id), n + " touched original " + id);
        }
    }

    @Test
    void linkToAFurniOutsideTheSelectionIsKept() throws Exception {
        h.exporter.cacheWiredConfig(new PresetWiredSelector(3, new ArrayList<>(), "", new ArrayList<>(List.of(1, TILE)),
                new ArrayList<>(), false, false, new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
        copyMode();
        assertNull(runner.start(ghost, ItemSource.ONLY_INVENTORY, false, status::add));
        runToEnd();
        HPacket save = h.toServer.stream().filter(p -> p.packetIncompleteIdentifier().equals("UpdateSelector")).findFirst().orElseThrow();
        save.resetReadIndex();
        List<Integer> items = new PresetWiredSelector(save).getItems();
        assertEquals(2, items.size(), items.toString());
        assertTrue(items.contains(TILE), "the furni outside the selection keeps its link: " + items);
        assertFalse(items.contains(1), "the selected furni is replaced by its copy: " + items);
    }

    @Test
    void presetIsPlacedAtTheGhost() throws Exception {
        java.util.List<extension.tools.presetconfig.furni.PresetFurni> furni = new ArrayList<>(List.of(
                new extension.tools.presetconfig.furni.PresetFurni(1, "chair", new gearth.extensions.parsers.HPoint(0, 0, 0.0), 0, null),
                new extension.tools.presetconfig.furni.PresetFurni(2, "chair", new gearth.extensions.parsers.HPoint(1, 0, 0.0), 0, null)));
        furni.forEach(f -> f.setFurniName("chair"));
        extension.tools.presetconfig.PresetConfig preset = new extension.tools.presetconfig.PresetConfig(furni,
                new extension.tools.presetconfig.wired.PresetWireds(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                        new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new java.util.HashMap<>()),
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        gbuild.presets.PresetGhost g = gbuild.presets.PresetGhost.of(preset, new gearth.extensions.parsers.HPoint(1, 1), room,
                h.furniData::getFloorTypeId);
        assertNull(ghost.showPreset(g.pieces(), g.sources()));
        assertNull(runner.startPreset(ghost, g.cfg(), "teste", ItemSource.ONLY_INVENTORY, false, status::add));
        runToEnd();
        assertTrue(status.contains("Preset colocado: 2 mobis, 0 wireds"), status.toString());
        assertEquals(2, h.toServer.stream().filter(p -> p.packetIncompleteIdentifier().equals("PlaceObject")).count());
        assertEquals(1, ghost.undoCount());
    }

    @Test
    void presetRefusedWithoutAGhost() {
        assertEquals(CopyRunner.NO_PRESET_GHOST, runner.startPreset(ghost, null, "teste", ItemSource.ONLY_INVENTORY, false, status::add));
    }

    @Test
    void endsWithSummaryAndWarnings() throws Exception {
        copyMode();
        assertNull(runner.start(ghost, ItemSource.ONLY_INVENTORY, false, status::add));
        runToEnd();
        assertTrue(status.contains("Cópia pronta: 3 mobis, 1 wireds"), status.toString());
        assertTrue(status.contains("wired 3 (wf_slc_furni_area): marque a área de novo"), status.toString());
        assertTrue(status.stream().anyMatch(s -> s.startsWith("Colocando ")), status.toString());
    }
}
