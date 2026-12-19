package gbuild.ghost;

import gbuild.ghost.GhostValidator.Check;
import gbuild.ghost.GhostValidator.Result;
import gbuild.move.Direction;
import gbuild.move.MoveEngine;
import gbuild.move.MovePlanner;
import gbuild.move.StackTiles;
import gbuild.room.FloorFurni;
import gbuild.room.FloorItemCache;
import gbuild.room.RoomModel;
import gbuild.selection.GhostPackets;
import gbuild.selection.HighlightPackets;
import gbuild.selection.Selection;
import gearth.extensions.parsers.HFloorItem;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The ghost ("fantasma"): a wired-looking copy of the selected floor furni that only the user sees. It moves as one
 * block (arrows, Alt+drag and "Girar" in game, rotate, height), each piece painted grey/blue/red by
 * {@link GhostValidator}; Alocar then moves the real furni there through the stack tile.
 */
public class GhostController {

    public interface Scheduler { void later(long ms, Runnable r); }

    public static final String COPY_MODE = "Modo Copiar: use Colocar cópia.";
    public static final int GREY = 0xA8A8A8, BLUE = 0x3C78FF, RED = 0xFF3030, GHOST_TRANSPARENCY = 30;
    /** Chosen stack tile blink: wired "Brilho suave" (soft glow on the furni edges), pulsing, ease in-out, cyan. */
    public static final int TILE_COLOR = 0x00E5FF;
    private volatile int[] tileEffect = {HighlightPackets.TYPE_GLOW, 1, 4, TILE_COLOR}; // type, animation, easing, color
    static final long TILE_BLINK_MS = 2000;
    static final long REPAINT_MS = 350, VERIFY_MS = 500;
    private static final int FIRST_GHOST = 2_000_000_001, LAST_GHOST = 2_000_000_001 + 140_000_000 - 1;
    private static final Result REFUSED = new Result(Check.BLOCKED, "o servidor recusou");

    private final RoomModel room;
    private final FloorItemCache cache;
    private final Selection selection;
    private final MoveEngine engine;
    private final Consumer<HPacket> toClient;
    private final Consumer<String> log;
    private final Scheduler scheduler;
    private final Runnable refreshOutline;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    private volatile FurniSizes sizes = FurniSizes.ones();
    private volatile FurniTurns turns = FurniTurns.any();
    private GhostBlock block = null;
    private Map<Integer, Result> checks = Map.of();
    private Set<Integer> originals = Set.of();
    /** Pictures of a preset ghost's pieces (empty for a ghost of the selection). */
    private Map<Integer, HFloorItem> presetSources = Map.of();
    private boolean originalsVisible = true, followFloor = false, placing = false;
    private int chosenTile = -1;
    private final gbuild.undo.UndoHistory history = new gbuild.undo.UndoHistory();
    /** A stack tile type the user wants (any tile of it in the room); 0 = automatic. */
    private int tileType = 0;
    private long generation = 0;
    /** Manter seleção: after Alocar the furni stay chosen and their ghost comes back at once, ready to move again. */
    private volatile boolean keepSelection = false;
    private GhostMode mode = GhostMode.MOVE;

    public GhostController(RoomModel room, FloorItemCache cache, Selection selection, MoveEngine engine,
                           Consumer<HPacket> toClient, Consumer<String> log, Scheduler scheduler, Runnable refreshOutline) {
        this.room = room;
        this.cache = cache;
        this.selection = selection;
        this.engine = engine;
        this.toClient = toClient;
        this.log = log;
        this.scheduler = scheduler;
        this.refreshOutline = refreshOutline;
    }

    /** Ids in the ghost range: whatever the client says about them must never reach the server. */
    public static boolean isGhost(int id) { return id >= FIRST_GHOST && id <= LAST_GHOST; }

    public void setSizes(FurniSizes s) { sizes = s == null ? FurniSizes.ones() : s; }
    /** Which directions each furni really has (turns keep to them). */
    public void setTurns(FurniTurns t) { turns = t == null ? FurniTurns.any() : t; }
    public void setKeepSelection(boolean on) { keepSelection = on; }
    public void addListener(Runnable r) { listeners.add(r); }
    private void fire() { for (Runnable r : listeners) r.run(); }

    public synchronized boolean active() { return block != null || placing; }
    public synchronized GhostBlock block() { return block; }
    public synchronized Map<Integer, Result> checks() { return checks; }
    public synchronized boolean originalsVisible() { return originalsVisible; }

    /** What the room shows while a ghost is out: both, only the ghost (originals hidden), only the originals. */
    public enum View { BOTH, GHOST, ORIGINAL }

    private boolean ghostHidden = false;

    public synchronized View view() { return !originalsVisible ? View.GHOST : ghostHidden ? View.ORIGINAL : View.BOTH; }

    /** Client-only: hides the originals or makes the ghost invisible (and click-through); nothing moves on the server. */
    public void setView(View v) {
        setOriginalsVisible(v != View.GHOST);
        synchronized (this) {
            boolean hide = v == View.ORIGINAL;
            if (block == null || hide == ghostHidden) return;
            ghostHidden = hide;
            paint();
        }
        fire();
    }
    public synchronized void setFollowFloor(boolean on) { followFloor = on; }
    public void setStackTile(int id) {
        synchronized (this) {
            chosenTile = id;
            tileType = 0;
            blinkTile(id);
            if (block != null) { recheck(); paint(); }
        }
        fire();
    }

    /** Use any stack tile of this type in the room (0 = automatic); it replaces a tile chosen in the room. */
    public void setTileType(int typeId) {
        synchronized (this) {
            chosenTile = -1;
            tileType = typeId;
            int id = stackTile();
            if (typeId != 0 && id >= 0) blinkTile(id);
            if (block != null) { recheck(); paint(); }
        }
        fire();
    }

    /** Debug: try another look for the stack tile blink (type, animation, easing, color). */
    public synchronized void setTileEffect(int type, int animation, int easing, int color) {
        tileEffect = new int[]{type, animation, easing, color};
        if (chosenTile >= 0) blinkTile(chosenTile);
    }

    /** Any furni the user just chose (Preencher's floor) blinks like the chosen stack tile. */
    public void blink(int id) { blinkTile(id); }

    /** The chosen stack tile glows (pulsing) for a moment so the user sees which one it is, then stops. */
    private void blinkTile(int id) {
        int[] fx = tileEffect;
        toClient.accept(HighlightPackets.highlight(List.of(id), List.of(), fx[0], 100, fx[3], fx[1], fx[2]));
        scheduler.later(TILE_BLINK_MS, () ->
                toClient.accept(HighlightPackets.highlight(List.of(id), List.of(), fx[0], 0, fx[3])));
    }

    /** For the window: which stack tile Alocar will use. */
    public synchronized String tileInfo() {
        int id = stackTile();
        if (tileType != 0) return id < 0 ? "Não há lajota " + StackTiles.label(tileType) + " no quarto."
                : "Usando a lajota " + StackTiles.label(tileType) + ".";
        if (id < 0) return "Não há lajota no quarto. Ponha uma para subir, descer e importar.";
        String size = room.floor(id).map(f -> StackTiles.label(f.typeId())).orElse("?");
        return id == chosenTile ? "Usando a lajota " + size + " que você escolheu."
                : "Usando a lajota " + size + ", a menor que serve.";
    }

    /** The chosen stack tile if it is still in the room, else the smallest one that fits the biggest piece (-1: none). */
    public synchronized int stackTile() {
        return tileFor(block, originals);
    }

    /** The stack tile for moving block {@code b}, never one of {@code exclude}. */
    private int tileFor(GhostBlock b, Set<Integer> exclude) {
        if (chosenTile >= 0 && room.floor(chosenTile).isPresent() && !exclude.contains(chosenTile)) return chosenTile;
        if (tileType != 0)
            return room.floor().stream().filter(f -> f.typeId() == tileType && !exclude.contains(f.id()))
                    .mapToInt(FloorFurni::id).findFirst().orElse(-1);
        int needW = 1, needH = 1;
        if (b != null)
            for (GhostPiece p : b.pieces()) {
                Footprint f = Footprint.of(p.x(), p.y(), p.dir(), sizes.dims(p.typeId()));
                needW = Math.max(needW, f.w());
                needH = Math.max(needH, f.h());
            }
        return StackTiles.find(room, needW, needH, exclude); // a furni being moved is never the helper tile
    }

    // ---- start / stop ----

    public String confirm() {
        synchronized (this) {
            if (active()) return "O fantasma já está ativo.";
            // only a tile the user chose stays out of the block; any other selected tile moves with it
            int tile = chosenTile >= 0 && room.floor(chosenTile).isPresent() ? chosenTile : -1;
            List<FloorFurni> furni = new ArrayList<>();
            int missing = 0, tilesOut = 0;
            for (int id : selection.floorIds()) {
                if (id == tile) continue;
                Optional<FloorFurni> f = room.floor(id);
                // Mover: stack tiles only help place the furni, so a tile picked with them (an area) stays put
                if (mode == GhostMode.MOVE && f.isPresent() && StackTiles.isStackTile(f.get().typeId())) { tilesOut++; continue; }
                if (f.isEmpty() || cache.get(id).isEmpty()) missing++;
                else furni.add(f.get());
            }
            if (furni.isEmpty() && missing == 0) return "Selecione mobis de chão primeiro.";
            if (missing > 0) return "Recarregue o quarto: faltam dados de " + missing + " mobi(s).";
            if (tilesOut > 0) log.accept(tilesOut + (tilesOut == 1 ? " lajota ficou" : " lajotas ficaram")
                    + " de fora: no Mover elas só ajudam a posicionar os mobis.");
            show(GhostBlock.of(furni), null);
            log.accept("Fantasma: " + furni.size() + " peças. Mova, gire e use "
                    + (mode == GhostMode.COPY ? "Colocar cópia" : "Alocar") + " (ou Cancelar).");
        }
        fire();
        return null;
    }

    /**
     * A ghost of a preset (pieces with fake ids, no furni in the room): only pictures, always in Copiar mode.
     * {@code sources} gives the picture of each piece.
     */
    public String showPreset(List<FloorFurni> pieces, Map<Integer, HFloorItem> sources) {
        synchronized (this) {
            if (active()) return "O fantasma já está ativo.";
            if (pieces.isEmpty()) return "O preset não tem mobis que o jogo conheça.";
            mode = GhostMode.COPY;
            presetSources = Map.copyOf(sources);
            show(GhostBlock.of(pieces), null);
        }
        fire();
        return null;
    }

    private Optional<HFloorItem> sourceOf(int realId) {
        HFloorItem f = presetSources.get(realId);
        return f != null ? Optional.of(f) : cache.get(realId);
    }

    /** Puts a new block on screen: ghosts added, originals click-through, colors. forced = fixed colors, or null. */
    private void show(GhostBlock b, Map<Integer, Result> forced) {
        generation++;
        block = b;
        originals = new LinkedHashSet<>();
        if (presetSources.isEmpty()) for (GhostPiece p : b.pieces()) originals.add(p.realId());
        originalsVisible = true;
        ghostHidden = false;
        for (GhostPiece p : b.pieces())
            sourceOf(p.realId()).ifPresent(src ->
                    toClient.accept(GhostPackets.add(src, p.ghostId(), p.x(), p.y(), p.z(), p.dir())));
        if (!originals.isEmpty()) toClient.accept(HighlightPackets.transparency(originals, List.of(), 0, true));
        if (forced == null) recheck(); else checks = forced;
        paint();
        long gen = generation;
        scheduler.later(REPAINT_MS, () -> { synchronized (this) { if (gen == generation && block != null) paint(); } });
    }

    public void cancel() {
        boolean had;
        synchronized (this) { had = block != null; clear0(); }
        if (had) log.accept("Fantasma cancelado: nada foi mexido.");
        fire();
    }

    /** Removes the ghost and gives the originals back (room change, close). */
    public void clear() {
        synchronized (this) { clear0(); placing = false; chosenTile = -1; }
        fire();
    }

    /** Another room: the ghost goes and the undo history is forgotten (its furni are not here). */
    public void roomChanged() {
        synchronized (this) { history.clear(); }
        clear();
    }

    private void clear0() {
        generation++;
        if (block == null) return;
        for (GhostPiece p : block.pieces()) toClient.accept(GhostPackets.remove(p.ghostId()));
        restoreOriginals();
        presetSources = Map.of();
        block = null;
        checks = Map.of();
    }

    private void restoreOriginals() {
        if (!originalsVisible) {
            for (int id : originals) cache.get(id).ifPresent(f -> toClient.accept(addAsIs(f)));
            originalsVisible = true;
        }
        if (!originals.isEmpty()) toClient.accept(HighlightPackets.transparency(originals, List.of(), 0, false));
        originals = Set.of();
        refreshOutline.run();
    }

    private static HPacket addAsIs(HFloorItem f) {
        HPacket p = new HPacket("ObjectAdd", HMessage.Direction.TOCLIENT);
        f.appendToPacket(p);
        p.appendString(f.getOwnerName() == null ? "" : f.getOwnerName());
        return p;
    }

    public void setOriginalsVisible(boolean visible) {
        synchronized (this) {
            if (block == null || visible == originalsVisible) return;
            originalsVisible = visible;
            if (!visible) {
                for (int id : originals) toClient.accept(GhostPackets.remove(id));
            } else {
                for (int id : originals) cache.get(id).ifPresent(f -> toClient.accept(addAsIs(f)));
                toClient.accept(HighlightPackets.transparency(originals, List.of(), 0, true));
                refreshOutline.run();
            }
        }
        fire();
    }

    // ---- editing ----

    public static final String CONFIRM_FIRST =
            "Confirme a seleção primeiro: sem o fantasma, as setas e a altura não mexem em nada.";

    /** Window arrows: they only ever move the ghost; without one nothing happens. */
    public String arrow(Direction d, int step) {
        if (!active()) return CONFIRM_FIRST;
        move(d, step);
        return null;
    }

    /** Window height buttons: only the ghost, like the arrows. */
    public String heightStep(int hundredths) {
        if (!active()) return CONFIRM_FIRST;
        raise(hundredths);
        return null;
    }

    public void move(Direction d, int step) {
        synchronized (this) {
            if (block == null || block.isEmpty()) return;
            GhostPiece ref = block.pieces().get(0);
            int dx = d.dx * step, dy = d.dy * step;
            double dz = followFloor ? GhostBlock.floorDelta(room::floorLevel, ref.x(), ref.y(), ref.x() + dx, ref.y() + dy) : 0;
            apply(block.translate(dx, dy, dz), true);
        }
        fire();
    }

    public void raise(int hundredths) {
        synchronized (this) { if (block != null) apply(block.raise(hundredths), false); }
        fire();
    }

    /** Mirrors the whole ghost left↔right or front↔back; the furni face the mirrored way. */
    public void mirror(boolean leftRight) {
        synchronized (this) { if (block != null) apply(block.mirror(leftRight, sizes, turns), false); }
        fire();
    }

    public void rotate(boolean clockwise) {
        synchronized (this) { if (block != null) apply(block.rotate(clockwise, sizes, turns), false); }
        fire();
    }

    /** The client asked to move/turn a ghost (Alt+drag, "Girar"): the whole block follows. */
    public void onClientMove(int ghostId, int x, int y, int dir) {
        synchronized (this) {
            if (block == null) return;
            GhostBlock nb = block.fromClientMove(ghostId, x, y, dir, room::floorLevel, followFloor, sizes, turns);
            // always redraw: the client must see the dragged ghost snap back into the block
            apply(nb, false, true);
        }
        fire();
    }

    private void apply(GhostBlock nb, boolean slide) { apply(nb, slide, false); }

    private void apply(GhostBlock nb, boolean slide, boolean redrawAll) {
        GhostBlock old = block;
        block = nb;
        recheck();
        for (GhostPiece p : nb.pieces()) {
            GhostPiece o = old.byRealId(p.realId()).orElse(p);
            if (o.equals(p) && !redrawAll) continue;
            if (slide && o.dir() == p.dir()) {
                toClient.accept(GhostPackets.slide(p.ghostId(), o.x(), o.y(), o.z(), p.x(), p.y(), p.z()));
            } else {
                sourceOf(p.realId()).ifPresent(src ->
                        toClient.accept(GhostPackets.update(src, p.ghostId(), p.x(), p.y(), p.z(), p.dir())));
            }
        }
        paint();
        long gen = ++generation;
        scheduler.later(REPAINT_MS, () -> { synchronized (this) { if (gen == generation && block != null) paint(); } });
    }

    public synchronized GhostMode mode() { return mode; }

    /** What a copy needs from the ghost, read at once. */
    public record CopyView(GhostMode mode, GhostBlock now, GhostBlock start, Set<Integer> red, List<int[]> occupied) {}

    /** The ghost as a copy sees it, or empty without a ghost. occupied = every ghost tile and the stack tile's tile. */
    public synchronized Optional<CopyView> copyView() {
        if (block == null) return Optional.empty();
        Set<Integer> red = new LinkedHashSet<>(PlacePlanner.cut(checks));
        List<int[]> occupied = new ArrayList<>();
        for (GhostPiece p : block.pieces()) occupied.addAll(Footprint.of(p.x(), p.y(), p.dir(), sizes.dims(p.typeId())).tiles());
        room.floor(stackTile()).ifPresent(t -> occupied.add(new int[]{t.x(), t.y()}));
        return Optional.of(new CopyView(mode, block, block.startBlock(), red, occupied));
    }

    /** Records furni a copy put in the room: Desfazer picks them up. */
    public void pushPlaced(String label, List<Integer> placed) {
        if (placed.isEmpty()) return;
        synchronized (this) { history.push(new gbuild.undo.UndoEntry(label, List.of(), placed)); }
        fire();
    }

    /** Mover or Copiar: in Copiar the originals stay where they are, so they count as obstacles. Repaints at once. */
    public void setMode(GhostMode m) {
        synchronized (this) {
            if (m == null || m == mode) return;
            mode = m;
            if (block == null) return;
            recheck();
            paint();
        }
        fire();
    }

    private void recheck() {
        Set<Integer> ignore = new HashSet<>(mode == GhostMode.COPY ? Set.of() : originals);
        int tile = stackTile();
        if (tile >= 0) ignore.add(tile);
        checks = GhostValidator.check(block, room, sizes, ignore, tile, mode == GhostMode.MOVE);
    }

    /** Wired look: tint per color group + 30% transparency, clicks hit the ghost. */
    private void paint() {
        Map<Integer, List<Integer>> byColor = new LinkedHashMap<>();
        List<Integer> all = new ArrayList<>();
        for (GhostPiece p : block.pieces()) {
            byColor.computeIfAbsent(color(p.realId()), c -> new ArrayList<>()).add(p.ghostId());
            all.add(p.ghostId());
        }
        for (Map.Entry<Integer, List<Integer>> e : byColor.entrySet())
            toClient.accept(HighlightPackets.highlight(e.getValue(), List.of(), HighlightPackets.TYPE_TINT, 100, e.getKey()));
        toClient.accept(HighlightPackets.transparency(all, List.of(), ghostHidden ? 100 : GHOST_TRANSPARENCY, ghostHidden));
    }

    private int color(int realId) {
        Result r = checks.get(realId);
        if (r == null || r.check() == Check.OK) return GREY;
        return r.check() == Check.OVERLAP ? BLUE : RED;
    }

    public synchronized String summary() {
        if (block == null) return placing ? "Alocando..." : "";
        int g = 0, b = 0, r = 0;
        for (GhostPiece p : block.pieces()) {
            int c = color(p.realId());
            if (c == GREY) g++; else if (c == BLUE) b++; else r++;
        }
        StringBuilder sb = new StringBuilder(block.pieces().size() + " peças: " + g + " cinza, " + b + " azul, " + r + " vermelho");
        appendReasons(sb, "vermelho", Check.BLOCKED);
        appendReasons(sb, "azul", Check.OVERLAP);
        return sb.toString();
    }

    /** The window's short line: how many pieces, and how many sit on something (blue) or cannot go (red). */
    public synchronized String brief() {
        if (block == null) return placing ? "Alocando..." : "";
        int b = 0, r = 0;
        for (GhostPiece p : block.pieces()) {
            int c = color(p.realId());
            if (c == BLUE) b++; else if (c != GREY) r++;
        }
        String s = block.pieces().size() + (block.pieces().size() == 1 ? " peça" : " peças");
        if (b == 0 && r == 0) return s + " · tudo livre";
        if (b > 0) s += " · " + b + (b == 1 ? " sobreposta" : " sobrepostas");
        if (r > 0) s += " · " + r + (r == 1 ? " bloqueada" : " bloqueadas");
        return s;
    }

    private void appendReasons(StringBuilder sb, String label, Check kind) {
        Set<String> why = new LinkedHashSet<>();
        for (GhostPiece p : block.pieces()) {
            Result res = checks.get(p.realId());
            if (res != null && res.check() == kind) why.add(res.why());
        }
        if (!why.isEmpty()) sb.append(" · ").append(label).append(": ").append(String.join(", ", why));
    }

    // ---- Alocar ----

    public static final String NOTHING_TO_UNDO = "Nada para desfazer.";
    public static final String UNDO_GHOST_ACTIVE = "Termine ou cancele o fantasma antes de desfazer.";

    public synchronized int undoCount() { return history.size(); }

    /** Sends furni to the given spots, the same way an undo does (used to put back furni moved by mistake). */
    public String restore(String label, List<FloorFurni> spots) {
        synchronized (this) {
            if (active()) return UNDO_GHOST_ACTIVE;
            history.push(new gbuild.undo.UndoEntry(label, spots));
        }
        return undo();
    }

    /** Puts the furni of the last real action back where they were, through the stack tile. */
    public String undo() {
        synchronized (this) {
            if (active()) return UNDO_GHOST_ACTIVE;
            Optional<gbuild.undo.UndoEntry> top = history.pop();
            if (top.isEmpty()) return NOTHING_TO_UNDO;
            gbuild.undo.UndoEntry u = top.get();
            if (!u.placed().isEmpty()) {
                List<Integer> present = new ArrayList<>();
                for (int id : u.placed()) if (room.floor(id).isPresent()) present.add(id);
                if (present.isEmpty()) {
                    log.accept("Desfeito: " + u.label() + " (os mobis não estão mais no quarto).");
                    return null;
                }
                placing = true;
                long gen = ++generation;
                log.accept("Desfazendo: " + u.label() + "...");
                engine.submitPickups(present, () -> scheduler.later(VERIFY_MS, () -> pickupsDone(gen, u, present)));
                fire();
                return null;
            }
            List<FloorFurni> still = new ArrayList<>();
            for (FloorFurni f : u.before()) if (room.floor(f.id()).isPresent()) still.add(f);
            if (still.isEmpty()) {
                log.accept("Desfeito: " + u.label() + " (os mobis não estão mais no quarto).");
                return null;
            }
            GhostBlock b = GhostBlock.of(still);
            Map<Integer, Result> ok = new LinkedHashMap<>();
            Set<Integer> ids = new LinkedHashSet<>();
            for (FloorFurni f : still) { ok.put(f.id(), new Result(Check.OK, "")); ids.add(f.id()); }
            MovePlanner.Plan plan = PlacePlanner.plan(b, ok, room, tileFor(b, ids), t -> sizes.dims(t));
            if (plan.problem() != null) { history.push(u); return plan.problem(); }
            placing = true;
            long gen = ++generation;
            log.accept("Desfazendo: " + u.label() + "...");
            Map<Integer, FloorFurni> targets = new LinkedHashMap<>(plan.floorTargets());
            engine.submit(plan, () -> scheduler.later(VERIFY_MS, () -> undoDone(gen, u, targets)));
        }
        fire();
        return null;
    }

    private void pickupsDone(long gen, gbuild.undo.UndoEntry u, List<Integer> ids) {
        synchronized (this) {
            if (gen != generation || !placing) return;
            placing = false;
            StringJoiner left = new StringJoiner(", ");
            for (int id : ids) if (room.floor(id).isPresent()) left.add(Integer.toString(id));
            log.accept("Desfeito: " + u.label() + (left.length() == 0 ? "." : " — ficaram no quarto: " + left + "."));
        }
        fire();
    }

    private void undoDone(long gen, gbuild.undo.UndoEntry u, Map<Integer, FloorFurni> targets) {
        synchronized (this) {
            if (gen != generation || !placing) return;
            placing = false;
            StringJoiner failed = new StringJoiner(", ");
            for (FloorFurni t : targets.values()) {
                Optional<FloorFurni> now = room.floor(t.id());
                if (now.isPresent() && (now.get().x() != t.x() || now.get().y() != t.y() || Math.abs(now.get().z() - t.z()) >= 0.005))
                    failed.add(Integer.toString(t.id()));
            }
            log.accept("Desfeito: " + u.label() + (failed.length() == 0 ? "." : " — não voltaram: " + failed + "."));
        }
        fire();
    }

    public String allocate() {
        String msg;
        synchronized (this) {
            if (block == null) return placing ? "Já está alocando." : "Nada para alocar.";
            if (mode == GhostMode.COPY) return COPY_MODE;
            MovePlanner.Plan plan = PlacePlanner.plan(block, checks, room, stackTile(), t -> sizes.dims(t));
            if (plan.problem() != null) return plan.problem();
            List<Integer> cut = PlacePlanner.cut(checks);
            Map<Integer, FloorFurni> targets = new LinkedHashMap<>(plan.floorTargets());
            Map<Integer, Result> cutWhy = new LinkedHashMap<>(checks);
            Map<Integer, FloorFurni> before = new LinkedHashMap<>();
            for (int id : targets.keySet()) room.floor(id).ifPresent(f -> before.put(id, f));

            for (GhostPiece p : block.pieces()) toClient.accept(GhostPackets.remove(p.ghostId()));
            restoreOriginals();
            block = null;
            checks = Map.of();
            placing = true;
            long gen = ++generation;

            StringBuilder sb = new StringBuilder("Alocando " + targets.size() + " mobi(s).");
            if (!cut.isEmpty()) {
                sb.append(" Ficaram (vermelho): ");
                StringJoiner j = new StringJoiner(", ");
                for (int id : cut) j.add(id + " (" + cutWhy.get(id).why() + ")");
                sb.append(j);
            }
            msg = sb.toString();
            log.accept(msg);
            engine.submit(plan, () -> scheduler.later(VERIFY_MS, () -> verify(gen, targets, before)));
        }
        fire();
        return null;
    }

    /** After Alocar: furni that did not land where their ghost was come back as a red ghost at that spot. */
    private void verify(long gen, Map<Integer, FloorFurni> targets, Map<Integer, FloorFurni> before) {
        Set<Integer> arrived = new HashSet<>();
        boolean again = false;
        synchronized (this) {
            if (gen != generation || !placing) return;
            placing = false;
            List<FloorFurni> failed = new ArrayList<>();
            for (FloorFurni t : targets.values()) {
                Optional<FloorFurni> now = room.floor(t.id());
                if (now.isEmpty()) continue; // picked up meanwhile: nothing to put back
                FloorFurni f = now.get();
                if (f.x() != t.x() || f.y() != t.y() || Math.floorMod(f.rot(), 8) != t.rot() || Math.abs(f.z() - t.z()) >= 0.005)
                    failed.add(t);
            }
            arrived.addAll(targets.keySet());
            for (FloorFurni t : failed) arrived.remove(t.id());
            List<FloorFurni> undo = new ArrayList<>();
            for (int id : arrived) if (before.containsKey(id)) undo.add(before.get(id));
            if (!undo.isEmpty()) history.push(new gbuild.undo.UndoEntry("Alocar " + undo.size() + " mobi(s)", undo));
            if (failed.isEmpty()) {
                log.accept("Alocado: " + targets.size() + " mobi(s).");
                again = keepSelection;
            } else {
                Map<Integer, Result> red = new LinkedHashMap<>();
                StringJoiner j = new StringJoiner(", ");
                for (FloorFurni t : failed) { red.put(t.id(), REFUSED); j.add(Integer.toString(t.id())); }
                show(GhostBlock.of(failed), red);
                log.accept(failed.size() + " mobi(s) não chegaram (" + j + "): ficaram em vermelho para ajustar e alocar de novo.");
            }
        }
        // furni that went where the ghost was are done: they leave the selection (and lose the white outline)
        if (again) { confirm(); return; }            // confirm() repaints and tells the listeners
        if (!arrived.isEmpty() && !keepSelection) {
            Set<Integer> keep = new LinkedHashSet<>(selection.floorIds());
            keep.removeAll(arrived);
            selection.set(keep, selection.wallIds());
        }
        fire();
    }
}
