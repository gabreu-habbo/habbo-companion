package gbuild.character;

import gearth.protocol.HMessage;
import gearth.services.packet_info.PacketInfo;
import gearth.services.packet_info.PacketInfoManager;

/** Packet lists name things "Dance" or "DanceMessageComposer"; this finds whichever the hotel's list has. */
public final class PacketNames {

    private PacketNames() { }

    public static String resolve(PacketInfoManager names, HMessage.Direction d, String name) {
        PacketInfo i = find(names, d, name);
        return i == null ? null : i.getName();
    }

    public static int header(PacketInfoManager names, HMessage.Direction d, String name) {
        PacketInfo i = find(names, d, name);
        return i == null ? -1 : i.getHeaderId();
    }

    private static PacketInfo find(PacketInfoManager names, HMessage.Direction d, String name) {
        if (names == null || name == null) return null;
        String[] tries = d == HMessage.Direction.TOSERVER
                ? new String[]{name, name + "MessageComposer", name + "Composer"}
                : new String[]{name, name + "MessageEvent", name + "Event"};
        for (String t : tries) {
            PacketInfo i = names.getPacketInfoFromName(d, t);
            if (i != null) return i;
        }
        return null;
    }
}
