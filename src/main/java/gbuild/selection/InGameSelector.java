package gbuild.selection;

import gearth.extensions.ExtensionBase;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;

/**
 * "Modo seleção": while on (off by default), clicking a furni in game selects it instead of using it.
 * Every furni interaction packet is blocked before it reaches the server (nothing turns on, rotates, is picked up
 * or fires a click wired) and the furni toggles in the selection. Off: the game is never touched.
 */
public class InGameSelector {

    public static final boolean DEFAULT_SELECTION_MODE = false;

    /** Floor packets whose first int is the furni id. */
    private static final String[] FLOOR_PACKETS = {
            "ClickFurni", "UseFurniture", "MoveObject", "PickupObject", "SetRandomState", "ThrowDice", "DiceOff",
            "SpinWheelOfFortune", "EnterOneWayDoor", "CreditFurniRedeem", "SetObjectData"
    };
    /** Wall packets whose first int is the item id. */
    private static final String[] WALL_PACKETS = {"UseWallItem", "MoveWallItem", "SetItemData"};

    /** Collapses the packets of one double-click into a single toggle per furni. */
    static final class ToggleDebounce {
        private final long windowMs;
        private final Map<Integer, Long> last = new HashMap<>();
        ToggleDebounce(long windowMs) { this.windowMs = windowMs; }
        synchronized boolean accept(int key, long nowMs) {
            Long prev = last.get(key);
            last.put(key, nowMs);
            return prev == null || nowMs - prev > windowMs;
        }
    }

    private final Selection selection;
    private final IntPredicate floorExists;
    private final IntPredicate wallExists;
    private final ToggleDebounce debounce = new ToggleDebounce(400);
    private volatile boolean selectionMode = DEFAULT_SELECTION_MODE;
    private volatile Consumer<String> log = s -> {};
    private volatile IntPredicate ownMove = id -> false;
    private volatile IntPredicate ignore = id -> false;
    private volatile BooleanSupplier locked = () -> false;
    private volatile IntConsumer pickNext = null;

    /** Which furni the current screen picks: Mover/Copiar floor only, Parede wall only, Apagar/Exportar both. */
    public enum Kinds { FLOOR, WALL, BOTH }

    /** What a selection click lands on. */
    public enum Target { FLOOR, WALL, WRONG_KIND, MISSING }

    static Target target(boolean floorFound, boolean wallFound, Kinds kinds) {
        if (floorFound) return kinds == Kinds.WALL ? Target.WRONG_KIND : Target.FLOOR;
        if (wallFound) return kinds == Kinds.FLOOR ? Target.WRONG_KIND : Target.WALL;
        return Target.MISSING;
    }

    /** A furni G-Build does not know (not read from the room) is never stopped: the game must keep working. */
    static boolean blocksClick(Target t) { return t != Target.MISSING; }

    private volatile Kinds kinds = Kinds.BOTH;

    public void setKinds(Kinds k) { kinds = k; }

    /** What to do with one furni packet the client sends. */
    public enum Action { PASS, PICK, BLOCK_ONLY, TOGGLE }

    static Action decide(boolean selectionMode, boolean locked, boolean ignored, boolean armed) {
        if (ignored) return Action.PASS;
        if (armed) return Action.PICK;
        if (!selectionMode) return Action.PASS;
        return locked ? Action.BLOCK_ONLY : Action.TOGGLE;
    }

    public InGameSelector(ExtensionBase ext, Selection selection, IntPredicate floorExists, IntPredicate wallExists) {
        this.selection = selection;
        this.floorExists = floorExists;
        this.wallExists = wallExists;
        for (String name : FLOOR_PACKETS) ext.intercept(HMessage.Direction.TOSERVER, name, m -> onPacket(m, name, false));
        for (String name : WALL_PACKETS) ext.intercept(HMessage.Direction.TOSERVER, name, m -> onPacket(m, name, true));
    }

    public void setSelectionMode(boolean on) { selectionMode = on; }
    public boolean isSelectionMode() { return selectionMode; }
    public void setLog(Consumer<String> log) { this.log = log; }
    /** Furni being moved by G-Build itself: their packets pass even in selection mode. */
    public void setOwnMove(IntPredicate p) { ownMove = p; }

    /** Ids this selector never touches (the ghost copies, handled elsewhere). */
    public void setIgnore(IntPredicate p) { ignore = p; }
    /** While true, selection clicks are still blocked but do not change the selection. */
    public void setLocked(BooleanSupplier s) { locked = s; }
    /** The next floor furni the user clicks (any mode) is blocked and its id handed to {@code onFloorId}, once. */
    public void pickNext(IntConsumer onFloorId) { pickNext = onFloorId; }
    public void cancelPick() { pickNext = null; }

    /** The furni id in a furni packet: the first int, except PickupObject which is [category, id]. */
    static int furniId(String name, HPacket p) {
        try {
            if (name.equals("PickupObject")) p.readInteger();
            return p.readInteger();
        } finally {
            p.resetReadIndex();
        }
    }

    /**
     * Whether a click hit a wall item. Floor and wall items have their own numbers, so a floor click (a floor packet,
     * positive id) is never a wall item, even when the app has not read that floor furni and a wall item shares its
     * number. {@code wallPacket}: a wall item packet, or one that may carry either kind (PickupObject).
     */
    static boolean isWall(boolean floor, boolean wallPacket, int id, IntPredicate wallExists) {
        return !floor && (wallPacket || id < 0) && wallExists.test(Math.abs(id));
    }

    /** Ocultar on: a click on a furni the app knows hides it, unless a ghost, an own move or a pick takes it first. */
    static boolean hides(boolean hideMode, boolean ignored, boolean picking, boolean floor, boolean wall) {
        return hideMode && !ignored && !picking && (floor || wall);
    }

    private volatile java.util.function.BiConsumer<Integer, Boolean> hideClick = null;

    /** Ocultar: while set, each furni clicked in the game is blocked and handed over (id, is wall item); null: off. */
    public void setHideClick(java.util.function.BiConsumer<Integer, Boolean> h) { hideClick = h; }

    static boolean blocks(boolean selectionMode, int id, IntPredicate ownMove) {
        return selectionMode && !ownMove.test(Math.abs(id));
    }

    private void onPacket(HMessage m, String name, boolean wallPacket) {
        long now = System.currentTimeMillis();
        HPacket p = m.getPacket();
        int id = furniId(name, p);
        IntConsumer armed = pickNext;
        boolean canPick = armed != null && !wallPacket && id > 0 && floorExists.test(id);
        java.util.function.BiConsumer<Integer, Boolean> hide = hideClick;
        if (hide != null && id != 0) {
            boolean known = !wallPacket && floorExists.test(id);
            boolean onWall = isWall(known, wallPacket || name.equals("PickupObject"), id, wallExists);
            boolean ignored = ignore.test(Math.abs(id)) || ownMove.test(Math.abs(id));
            if (hides(true, ignored, canPick, known, onWall)) {
                m.setBlocked(true);
                if (debounce.accept(onWall ? -Math.abs(id) : id, now)) hide.accept(Math.abs(id), onWall);
                return;
            }
        }
        Action a = decide(selectionMode, locked.getAsBoolean(), ignore.test(Math.abs(id)) || ownMove.test(Math.abs(id)), canPick);
        if (a == Action.PASS) return;
        // ClickFurni may carry wall items as negative ids
        boolean floor = !wallPacket && floorExists.test(id);
        boolean wall = isWall(floor, wallPacket || name.equals("PickupObject"), id, wallExists);
        Target t = target(floor, wall, kinds);
        if (a != Action.PICK && !blocksClick(t)) {
            if (debounce.accept(id, now))
                log.accept("Esse mobi (id " + id + ") não foi lido do quarto: o clique foi para o jogo. Para selecionar, saia e entre no quarto de novo.");
            return;
        }
        m.setBlocked(true);
        if (a == Action.PICK) {
            pickNext = null;
            armed.accept(id);
            return;
        }
        if (a == Action.BLOCK_ONLY) {
            if (debounce.accept(id, now)) log.accept("Seleção travada: cancele o fantasma para mudar");
            return;
        }

        switch (t) {
            case FLOOR -> { if (debounce.accept(id, now)) selection.toggleFloor(id); }
            case WALL -> { int wid = Math.abs(id); if (debounce.accept(-wid, now)) selection.toggleWall(wid); }
            case WRONG_KIND -> {
                if (debounce.accept(wall ? -Math.abs(id) : id, now))
                    log.accept(wall ? "Esse clique pegou um mobi de parede: aqui só mobis de chão (use Área se ele estiver na frente)."
                            : "Esse é um mobi de chão: na aba Parede só itens de parede.");
            }
            case MISSING -> { }
        }
    }
}
