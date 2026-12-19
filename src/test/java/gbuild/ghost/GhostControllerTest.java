package gbuild.ghost;

import gbuild.move.Direction;
import gbuild.move.MoveEngine;
import gbuild.move.StackTiles;
import gbuild.room.FloorFurni;
import gbuild.room.FloorItemCache;
import gbuild.room.RoomModel;
import gbuild.selection.GhostPackets;
import gbuild.selection.Selection;
import gearth.extensions.parsers.HFloorItem;
import gearth.protocol.HPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GhostControllerTest {

    static final int TILE = 100, G1 = GhostPackets.ghostId(1), G2 = GhostPackets.ghostId(2);

    /** A 4x2 room: furni 1 at (0,0), furni 2 at (3,0) one unit up, a stack tile at (0,1); both selected. */
    final RoomModel room = new RoomModel();
    final FloorItemCache cache = new FloorItemCache();
    final Selection selection = new Selection();
    final List<String> client = new ArrayList<>(), server = new ArrayList<>(), log = new ArrayList<>();
    final int[] outlineRefreshes = {0};
    /** Furni the fake server refuses to move. */
    final Set<Integer> refused = new java.util.HashSet<>();
    double lastStackHeight = 0;

    final MoveEngine engine = new MoveEngine((name, args) -> {
        server.add(name + args);
        int id = (Integer) args.get(0);
        if (name.equals("SetCustomStackingHeight")) lastStackHeight = (Integer) args.get(1) / 100.0;
        if (name.equals("MoveObject") && id != TILE && !refused.contains(id)) {
            FloorFurni f = room.floor(id).orElseThrow();
            room.putFloor(new FloorFurni(id, f.typeId(), (Integer) args.get(1), (Integer) args.get(2), lastStackHeight,
                    (Integer) args.get(3)));
        }
    }, ms -> {}, Runnable::run);

    final GhostController ghost;

    GhostControllerTest() {
        room.setFloorPlan("0000\r0000\r");
        put(1, 0, 0, 0.0);
        put(2, 3, 0, 1.0);
        room.putFloor(new FloorFurni(TILE, StackTiles.SMALL, 0, 1, 0, 0));
        selection.set(Set.of(1, 2), Set.of());
        ghost = new GhostController(room, cache, selection, engine, p -> client.add(describe(p)), log::add,
                (ms, r) -> r.run(), () -> outlineRefreshes[0]++);
    }

    void put(int id, int x, int y, double z) {
        room.putFloor(new FloorFurni(id, 5, x, y, z, 0));
        room.putSizeZ(id, 0.5);
        HPacket p = new HPacket(0);
        p.appendInt(id); p.appendInt(5); p.appendInt(x); p.appendInt(y); p.appendInt(0);
        p.appendString(Double.toString(z)); p.appendString("0.5");
        p.appendInt(0); p.appendInt(0); p.appendString("0");
        p.appendInt(-1); p.appendInt(0); p.appendInt(7);
        HFloorItem f = new HFloorItem(p);
        f.setOwnerName("dono");
        cache.put(f);
    }

    static String describe(HPacket p) {
        p.resetReadIndex();
        String n = p.packetIncompleteIdentifier();
        switch (n) {
            case "ObjectAdd", "ObjectUpdate" -> {
                HFloorItem f = new HFloorItem(p);
                return n + " " + f.getId() + " " + f.getTile().getX() + "," + f.getTile().getY();
            }
            case "ObjectRemove" -> { return n + " " + p.readString(); }
            case "WiredFurniHighlight", "WiredFurniTransparency" -> {
                int c = p.readInteger();
                List<Integer> ids = new ArrayList<>();
                for (int i = 0; i < c; i++) ids.add(p.readInteger());
                ids.sort(null);
                if (n.equals("WiredFurniTransparency")) return n + " " + ids + " " + p.readInteger() + " " + p.readBoolean();
                int type = p.readInteger(), strength = p.readInteger(), color = p.readInteger();
                int anim = p.readInteger(), easing = p.readInteger();
                return n + " " + ids + " t" + type + " s" + strength + " " + Integer.toHexString(color).toUpperCase()
                        + (anim != 0 || easing != 0 ? " a" + anim + " e" + easing : "");
            }
            case "SlideObjectBundle" -> {
                int ox = p.readInteger(), oy = p.readInteger(), nx = p.readInteger(), ny = p.readInteger();
                p.readInteger();
                return n + " " + p.readInteger() + " " + ox + "," + oy + "->" + nx + "," + ny;
            }
            default -> { return n; }
        }
    }

    @Test
    void confirmAddsOneGhostPerPieceAndPaintsGrey() {
        assertNull(ghost.confirm());
        assertTrue(ghost.active());
        assertTrue(client.contains("ObjectAdd " + G1 + " 0,0"));
        assertTrue(client.contains("ObjectAdd " + G2 + " 3,0"));
        assertTrue(client.contains("WiredFurniHighlight " + List.of(G1, G2) + " t3 s100 A8A8A8"));
        assertTrue(client.contains("WiredFurniTransparency " + List.of(G1, G2) + " 30 false"));
        assertTrue(client.contains("WiredFurniTransparency [1, 2] 0 true"), "originals let clicks through");
        assertEquals("2 peças: 2 cinza, 0 azul, 0 vermelho", ghost.summary());
    }

    @Test
    void confirmNeedsASelection() {
        selection.clear();
        assertEquals("Selecione mobis de chão primeiro.", ghost.confirm());
        assertFalse(ghost.active());
    }

    @Test
    void everyPacketAboutAGhostIsBlocked() {
        assertTrue(GhostController.isGhost(G1));
        assertTrue(GhostController.isGhost(GhostPackets.ghostId(2147418118)));
        assertFalse(GhostController.isGhost(1));
        assertFalse(GhostController.isGhost(2147418118), "Builders Club ids are real furni");
    }

    @Test
    void clientDragOfOnePieceMovesAll() {
        ghost.confirm();
        client.clear();
        ghost.onClientMove(G2, 3, 1, 0);
        assertTrue(client.contains("ObjectUpdate " + G1 + " 0,1"));
        assertTrue(client.contains("ObjectUpdate " + G2 + " 3,1"));
        assertEquals(List.of(), server, "nothing about the ghost reaches the server");
    }

    @Test
    void arrowsSlideTheWholeBlock() {
        ghost.confirm();
        client.clear();
        ghost.move(Direction.DOWN_LEFT, 1);
        assertTrue(client.contains("SlideObjectBundle " + G1 + " 0,0->0,1"));
        assertTrue(client.contains("SlideObjectBundle " + G2 + " 3,0->3,1"));
    }

    @Test
    void movingIntoAnotherFurniPaintsBlueAndOffTheFloorRed() {
        room.putFloor(new FloorFurni(9, 5, 1, 1, 0, 0));
        room.putSizeZ(9, 1.0);
        ghost.confirm();
        ghost.move(Direction.DOWN, 1); // 1: (0,0)->(1,1) inside furni 9; 2: (3,0)->(4,1) off the floor
        assertTrue(client.contains("WiredFurniHighlight [" + G1 + "] t3 s100 3C78FF"));
        assertTrue(client.contains("WiredFurniHighlight [" + G2 + "] t3 s100 FF3030"));
        assertTrue(ghost.summary().startsWith("2 peças: 0 cinza, 1 azul, 1 vermelho"), ghost.summary());
    }

    @Test
    void cancelRestoresOriginalsAndRemovesGhosts() {
        ghost.confirm();
        ghost.setOriginalsVisible(false);
        assertTrue(client.contains("ObjectRemove 1"));
        client.clear();
        ghost.cancel();
        assertTrue(client.contains("ObjectRemove " + G1));
        assertTrue(client.contains("ObjectRemove " + G2));
        assertTrue(client.contains("ObjectAdd 1 0,0"), "hidden originals come back");
        assertTrue(client.contains("WiredFurniTransparency [1, 2] 0 false"));
        assertTrue(outlineRefreshes[0] > 0);
        assertFalse(ghost.active());
        assertEquals(List.of(), server);
    }

    @Test
    void roomChangeWhileActiveRestoresOriginals() {
        ghost.confirm();
        client.clear();
        ghost.clear();
        assertTrue(client.contains("WiredFurniTransparency [1, 2] 0 false"));
        assertFalse(ghost.active());
    }

    @Test
    void allocateMovesRealFurniToTheGhost() {
        ghost.confirm();
        ghost.move(Direction.DOWN_LEFT, 1);
        assertNull(ghost.allocate());
        assertEquals(new FloorFurni(1, 5, 0, 1, 0.0, 0), room.floor(1).orElseThrow());
        assertEquals(new FloorFurni(2, 5, 3, 1, 1.0, 0), room.floor(2).orElseThrow());
        assertFalse(ghost.active(), "all arrived: the ghost is gone");
        assertTrue(selection.isEmpty(), "moved furni are deselected");
        assertTrue(client.contains("ObjectRemove " + G1));
    }

    @Test
    void withKeepOnAllocateLeavesTheFurniChosenAndTheGhostReadyAgain() {
        ghost.setKeepSelection(true);
        ghost.confirm();
        ghost.move(Direction.DOWN_LEFT, 1);
        assertNull(ghost.allocate());
        assertEquals(new FloorFurni(1, 5, 0, 1, 0.0, 0), room.floor(1).orElseThrow());
        assertEquals(java.util.Set.of(1, 2), selection.floorIds(), "the moved furni stay chosen");
        assertTrue(ghost.active(), "the ghost is back, no Confirmar needed");
        assertTrue(ghost.block().pieces().stream().anyMatch(p -> p.realId() == 1 && p.x() == 0 && p.y() == 1),
                "the new ghost starts where the furni went");
        assertNull(ghost.allocate(), "it can be allocated again at once");
    }

    @Test
    void allocateCutsRedPiecesAndLogsThem() {
        ghost.confirm();
        ghost.move(Direction.DOWN_RIGHT, 1); // furni 2 to (4,0): off the floor
        assertNull(ghost.allocate());
        assertTrue(server.stream().noneMatch(s -> s.startsWith("MoveObject[2,")));
        assertEquals(1, room.floor(1).orElseThrow().x());
        assertTrue(log.stream().anyMatch(s -> s.contains("2 (fora do piso)")), log.toString());
    }

    @Test
    void rejectedMoveLeavesRedGhostOfThatPieceOnly() {
        refused.add(2);
        ghost.confirm();
        ghost.move(Direction.DOWN_LEFT, 1);
        client.clear();
        assertNull(ghost.allocate());
        assertTrue(ghost.active());
        assertEquals(List.of(2), ghost.block().pieces().stream().map(GhostPiece::realId).toList());
        assertTrue(client.contains("ObjectAdd " + G2 + " 3,1"), "the failed piece stays where it should have gone");
        assertTrue(client.contains("WiredFurniHighlight [" + G2 + "] t3 s100 FF3030"));
        assertTrue(log.stream().anyMatch(s -> s.contains("não chegaram")), log.toString());
        assertEquals(Set.of(2), selection.floorIds(), "only the furni that did not arrive stay selected");
    }

    @Test
    void noStackTileKeepsTheGhost() {
        room.removeFloor(TILE);
        ghost.confirm();
        ghost.move(Direction.DOWN_LEFT, 1);
        assertEquals(PlacePlanner.NO_TILE, ghost.allocate());
        assertTrue(ghost.active());
    }

    static final String TILE_MARK = " t1 s100 " + Integer.toHexString(GhostController.TILE_COLOR).toUpperCase() + " a1 e4";
    static final String TILE_OFF = " t1 s0 " + Integer.toHexString(GhostController.TILE_COLOR).toUpperCase();

    @Test
    void choosingAStackTileBlinksItThenStops() {
        room.putFloor(new FloorFurni(101, StackTiles.SMALL, 2, 1, 0, 0));
        ghost.setStackTile(101);
        assertEquals(List.of("WiredFurniHighlight [101]" + TILE_MARK, "WiredFurniHighlight [101]" + TILE_OFF), client);
    }

    @Test
    void theChosenTileIsNamedForTheWindow() {
        assertEquals("Usando a lajota 1x1, a menor que serve.", ghost.tileInfo());
        room.putFloor(new FloorFurni(101, 11855, 2, 1, 0, 0));
        ghost.setStackTile(101);
        assertEquals("Usando a lajota 8x8 que você escolheu.", ghost.tileInfo());
        room.removeFloor(101);
        room.removeFloor(TILE);
        assertEquals("Não há lajota no quarto. Ponha uma para subir, descer e importar.", ghost.tileInfo());
    }

    @Test
    void roomChangeForgetsTheChosenTile() {
        room.putFloor(new FloorFurni(101, StackTiles.SMALL, 2, 1, 0, 0));
        ghost.setStackTile(101);
        ghost.clear();
        assertEquals(TILE, ghost.stackTile(), "back to the room's smallest tile");
    }

    @Test
    void alocarDoesNotBlinkTheTileAgain() {
        room.putFloor(new FloorFurni(101, StackTiles.SMALL, 2, 1, 0, 0));
        ghost.setStackTile(101);
        ghost.confirm();
        ghost.move(Direction.DOWN_LEFT, 1);
        client.clear();
        ghost.allocate();
        assertFalse(client.contains("WiredFurniHighlight [101]" + TILE_MARK), client.toString());
    }

    @Test
    void automaticTileFitsTheBiggestPiece() {
        ghost.setSizes(t -> new int[]{1, 2});
        room.putFloor(new FloorFurni(102, 4931, 2, 1, 0, 0));
        ghost.confirm();
        assertEquals(102, ghost.stackTile());
        assertEquals("Usando a lajota 2x2, a menor que serve.", ghost.tileInfo());
    }

    @Test
    void briefIsTheShortLineForTheWindow() {
        assertEquals("", ghost.brief());
        ghost.confirm();
        assertEquals("2 peças · tudo livre", ghost.brief());
        room.putFloor(new FloorFurni(9, 5, 1, 1, 0, 0));
        room.putSizeZ(9, 1.0);
        ghost.move(Direction.DOWN, 1);
        assertEquals("2 peças · 1 sobreposta · 1 bloqueada", ghost.brief());
    }

    @Test
    void summaryTellsWhyPiecesAreRedOrBlue() {
        room.putFloor(new FloorFurni(9, 5, 1, 1, 0, 0));
        room.putSizeZ(9, 1.0);
        ghost.confirm();
        ghost.move(Direction.DOWN, 1);
        assertEquals("2 peças: 0 cinza, 1 azul, 1 vermelho · vermelho: fora do piso · azul: sobreposto a 9", ghost.summary());
    }

    @Test
    void inCopiarASelectedStackTileIsCopiedAndNeverTheAutomaticTile() {
        ghost.setMode(GhostMode.COPY);
        ghost.setSizes(t -> t == 4931 ? new int[]{2, 2} : new int[]{1, 2});
        room.putFloor(new FloorFurni(102, 4931, 2, 1, 0, 0));
        put(102, 2, 1, 0.0);
        room.putFloor(new FloorFurni(102, 4931, 2, 1, 0, 0));
        selection.set(Set.of(1, 2, 102), Set.of());
        ghost.confirm();
        assertTrue(ghost.block().byRealId(102).isPresent(), "the selected tile is copied with the block");
        assertNotEquals(102, ghost.stackTile());
    }

    @Test
    void aChosenFloorFurniBlinksLikeTheChosenTileThenStops() {
        client.clear();
        ghost.blink(77);
        assertEquals(List.of("WiredFurniHighlight [77] t1 s100 E5FF a1 e4", "WiredFurniHighlight [77] t1 s0 E5FF"), client);
    }

    @Test
    void aTileSizeUsesAnyTileOfThatSizeInTheRoom() {
        room.putFloor(new FloorFurni(103, 11854, 9, 9, 0, 0));
        ghost.setTileType(11854);
        assertEquals(103, ghost.stackTile());
        assertEquals("Usando a lajota 4x4.", ghost.tileInfo());
        assertTrue(client.stream().anyMatch(c -> c.startsWith("WiredFurniHighlight [103]")), "the tile it took blinks");
    }

    @Test
    void aTileSizeMissingFromTheRoomSaysSo() {
        ghost.setTileType(11855);
        assertEquals(-1, ghost.stackTile());
        assertEquals("Não há lajota 8x8 no quarto.", ghost.tileInfo());
    }

    @Test
    void choosingInTheRoomReplacesTheSizeAndBack() {
        room.putFloor(new FloorFurni(103, 11854, 9, 9, 0, 0));
        ghost.setTileType(11854);
        ghost.setStackTile(TILE);
        assertEquals(TILE, ghost.stackTile());
        ghost.setTileType(0);
        assertTrue(ghost.tileInfo().endsWith("a menor que serve."), ghost.tileInfo());
    }

    @Test
    void arrowsAndHeightDoNothingWithoutAConfirmedGhost() {
        assertEquals(GhostController.CONFIRM_FIRST, ghost.arrow(Direction.UP, 1));
        assertEquals(GhostController.CONFIRM_FIRST, ghost.heightStep(10));
        assertTrue(server.isEmpty(), server.toString());
        assertTrue(client.isEmpty(), client.toString());
    }

    @Test
    void arrowsMoveTheGhostOnceConfirmed() {
        ghost.confirm();
        assertNull(ghost.arrow(Direction.UP, 1));
        assertNull(ghost.heightStep(10));
        assertFalse(ghost.block().atStart());
        assertTrue(server.isEmpty(), "the ghost never talks to the server");
    }

    @Test
    void undoPutsAllocatedFurniBackWhereTheyWere() {
        ghost.confirm();
        ghost.move(Direction.DOWN_RIGHT, 1);
        assertNull(ghost.allocate());
        FloorFurni moved = room.floor(1).orElseThrow();
        assertNotEquals(0, moved.x() + moved.y(), "furni 1 left (0,0)");
        assertEquals(1, ghost.undoCount());
        server.clear();
        assertNull(ghost.undo());
        assertEquals(0, room.floor(1).orElseThrow().x());
        assertEquals(0, room.floor(1).orElseThrow().y());
        assertEquals(3, room.floor(2).orElseThrow().x());
        assertEquals(1.0, room.floor(2).orElseThrow().z(), 0.001);
        assertEquals(0, ghost.undoCount());
        assertTrue(log.stream().anyMatch(l -> l.startsWith("Desfeito: Alocar")), log.toString());
    }

    @Test
    void undoWaitsForTheGhostToEnd() {
        ghost.confirm();
        ghost.move(Direction.DOWN_RIGHT, 1);
        ghost.allocate();
        ghost.confirm();
        assertEquals(GhostController.UNDO_GHOST_ACTIVE, ghost.undo());
        assertEquals(1, ghost.undoCount());
    }

    @Test
    void nothingToUndo() {
        assertEquals(GhostController.NOTHING_TO_UNDO, ghost.undo());
    }

    @Test
    void roomChangeForgetsTheHistoryButClosingTheWindowDoesNot() {
        ghost.confirm();
        ghost.move(Direction.DOWN_RIGHT, 1);
        ghost.allocate();
        ghost.clear();
        assertEquals(1, ghost.undoCount());
        ghost.roomChanged();
        assertEquals(0, ghost.undoCount());
    }

    @Test
    void restoreSendsFurniToGivenSpots() {
        assertNull(ghost.restore("Devolver", List.of(new FloorFurni(1, 5, 2, 0, 1.5, 0))));
        assertEquals(2, room.floor(1).orElseThrow().x());
        assertEquals(1.5, room.floor(1).orElseThrow().z(), 0.001);
        assertTrue(log.stream().anyMatch(l -> l.startsWith("Desfeito: Devolver")), log.toString());
    }

    @Test
    void copyModeCountsOriginalsAsObstacles() {
        ghost.confirm();
        ghost.setMode(GhostMode.COPY);
        assertEquals(GhostMode.COPY, ghost.mode());
        assertTrue(ghost.summary().startsWith("2 peças: 0 cinza, 2 azul, 0 vermelho"), ghost.summary());
        assertTrue(ghost.summary().contains("azul: sobreposto a"), ghost.summary());
    }

    @Test
    void backToMoveModeIsGreyAgain() {
        ghost.confirm();
        ghost.setMode(GhostMode.COPY);
        ghost.setMode(GhostMode.MOVE);
        assertEquals("2 peças: 2 cinza, 0 azul, 0 vermelho", ghost.summary());
    }

    @Test
    void allocateRefusedInCopyMode() {
        ghost.confirm();
        ghost.setMode(GhostMode.COPY);
        assertEquals("Modo Copiar: use Colocar cópia.", ghost.allocate());
        assertTrue(server.isEmpty(), server.toString());
    }

    @Test
    void presetGhostHasNoOriginals() {
        int g = GhostPackets.ghostId(-1);
        assertNull(ghost.showPreset(List.of(new FloorFurni(-1, 5, 2, 1, 0.0, 0)),
                java.util.Map.of(-1, gbuild.presets.PresetGhost.source(-1, 5, "0"))));
        assertTrue(client.contains("ObjectAdd " + g + " 2,1"), client.toString());
        assertTrue(client.stream().noneMatch(c -> c.contains("[-1]")), client.toString());
        assertEquals(GhostMode.COPY, ghost.mode());
        client.clear();
        ghost.setOriginalsVisible(false);
        assertEquals(List.of(), client);
        ghost.cancel();
        assertEquals(List.of("ObjectRemove " + g), client.stream().filter(c -> !c.startsWith("Wired")).toList());
    }

    @Test
    void viewSwitchesBetweenBothOnlyTheGhostAndOnlyTheOriginals() {
        ghost.confirm();
        assertEquals(GhostController.View.BOTH, ghost.view());
        client.clear();

        ghost.setView(GhostController.View.GHOST);
        assertTrue(client.contains("ObjectRemove 1"), client.toString());
        assertEquals(GhostController.View.GHOST, ghost.view());
        client.clear();

        ghost.setView(GhostController.View.ORIGINAL);
        assertTrue(client.contains("ObjectAdd 1 0,0"), client.toString());
        assertTrue(client.contains("WiredFurniTransparency " + List.of(G1, G2) + " 100 true"), client.toString());
        client.clear();
        ghost.move(Direction.DOWN_LEFT, 1);
        assertEquals("WiredFurniTransparency " + List.of(G1, G2) + " 100 true",
                client.stream().filter(c -> c.startsWith("WiredFurniTransparency")).reduce((a, b) -> b).orElse(""),
                "a hidden ghost stays hidden while it moves");

        client.clear();
        ghost.setView(GhostController.View.BOTH);
        assertTrue(client.contains("WiredFurniTransparency " + List.of(G1, G2) + " 30 false"), client.toString());
        ghost.cancel();
        ghost.confirm();
        assertEquals(GhostController.View.BOTH, ghost.view(), "a new ghost starts showing both");
    }

    @Test
    void inMoverStackTilesStayOutOfTheGhostEvenWhenSelected() {
        selection.set(Set.of(1, 2, TILE), Set.of());               // an area that took the tile too
        assertNull(ghost.confirm());
        assertEquals("2 peças: 2 cinza, 0 azul, 0 vermelho", ghost.summary());
        assertTrue(log.stream().anyMatch(l -> l.contains("lajota")), log.toString());
        assertEquals(TILE, ghost.stackTile(), "the selected tile is still the helper");
    }
}
