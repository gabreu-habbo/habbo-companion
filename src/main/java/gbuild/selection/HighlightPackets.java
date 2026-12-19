package gbuild.selection;

import gearth.protocol.HMessage;
import gearth.protocol.HPacket;

import java.util.Collection;

/**
 * Client-only wired effects used to show the selection in game (layouts from Volt-Renderer, WIN63 client):
 * WiredFurniHighlight: int count, int[] ids (wall items negative), int type, int strength, int color, int animation, int easing.
 * WiredFurniTransparency: int count, int[] ids, int transparency (0 visible .. 100 invisible), bool clickThrough, int easing.
 */
public final class HighlightPackets {

    public static final int TYPE_OUTLINE = 0, TYPE_GLOW = 1, TYPE_TINT = 3, WHITE = 0xFFFFFF;

    private HighlightPackets() {}

    public static HPacket on(Collection<Integer> floor, Collection<Integer> wall) { return highlight(floor, wall, TYPE_OUTLINE, 100, WHITE); }

    public static HPacket off(Collection<Integer> floor, Collection<Integer> wall) { return highlight(floor, wall, TYPE_OUTLINE, 0, WHITE); }

    /** Transparency 0..100; clicks keep hitting the furni so selection mode still works. 0 = back to normal. */
    public static HPacket transparency(Collection<Integer> floor, Collection<Integer> wall, int percent) {
        return transparency(floor, wall, percent, false);
    }

    /** Transparency 0..100; with clickThrough the furni ignores the mouse and clicks hit what is under/over it. */
    public static HPacket transparency(Collection<Integer> floor, Collection<Integer> wall, int percent, boolean clickThrough) {
        HPacket p = new HPacket("WiredFurniTransparency", HMessage.Direction.TOCLIENT);
        p.appendInt(floor.size() + wall.size());
        for (int id : floor) p.appendInt(id);
        for (int id : wall) p.appendInt(-id);
        p.appendInt(Math.max(0, Math.min(100, percent)));
        p.appendBoolean(clickThrough);
        p.appendInt(0);
        return p;
    }

    /** Any highlight type (0 outline, 1 soft glow, 2 darken, 3 tint, 4 brighten, 5 neon); strength 0 removes it. */
    public static HPacket highlight(Collection<Integer> floor, Collection<Integer> wall, int type, int strength, int color) {
        return highlight(floor, wall, type, strength, color, 0, 0);
    }

    /** animation 0 steady / 1 pulsing; easing 0 instant, 1 linear, 2 ease-in, 3 ease-out, 4 ease-in-out (wired UI order). */
    public static HPacket highlight(Collection<Integer> floor, Collection<Integer> wall, int type, int strength, int color,
                                    int animation, int easing) {
        HPacket p = new HPacket("WiredFurniHighlight", HMessage.Direction.TOCLIENT);
        p.appendInt(floor.size() + wall.size());
        for (int id : floor) p.appendInt(id);
        for (int id : wall) p.appendInt(-id);
        p.appendInt(type);
        p.appendInt(strength);
        p.appendInt(color);
        p.appendInt(animation);
        p.appendInt(easing);
        return p;
    }
}
