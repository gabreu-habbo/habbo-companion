package gbuild.ghost;

import gearth.protocol.HPacket;

import java.util.Set;

/** Decides whether a packet the client sends is about a ghost (and so must never reach the server). */
public final class GhostGuard {

    private GhostGuard() {}

    /**
     * The furni packets the client can send about a ghost. Only these are looked at: in any other packet the same
     * bytes may be text (the navigator's "myworld_view" reads as an int in the ghost range) and must pass.
     */
    public static final Set<String> GUARDED = Set.of(
            "ClickFurni", "UseFurniture", "MoveObject", "PickupObject", "SetRandomState", "ThrowDice", "DiceOff",
            "SpinWheelOfFortune", "EnterOneWayDoor", "CreditFurniRedeem", "SetObjectData", "SetCustomStackingHeight",
            "UseWallItem", "MoveWallItem", "SetItemData");

    /** True if this furni packet's id is a ghost id: the 1st int, except PickupObject which is [category, id]. */
    public static boolean aboutGhost(String name, HPacket p) {
        if (!GUARDED.contains(name)) return false;
        try {
            if (name.equals("PickupObject")) p.readInteger();
            return GhostController.isGhost(p.readInteger());
        } catch (RuntimeException e) {
            return false;
        } finally {
            p.resetReadIndex();
        }
    }
}
