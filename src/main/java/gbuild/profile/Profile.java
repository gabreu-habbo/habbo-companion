package gbuild.profile;

import gearth.protocol.HPacket;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * The corner profile: who is connected (UserObject: id, name, figure) and the room they are in
 * (GetGuestRoomResult: enter flag, then flat id and room name). The head picture is Habbo's own avatar imaging.
 */
public final class Profile {

    public record User(int id, String name, String figure) {}

    public record Room(int id, String name) {}

    private Profile() {}

    public static User user(HPacket p) {
        try {
            return new User(p.readInteger(), p.readString(), p.readString());
        } catch (RuntimeException e) {
            return null;
        } finally { p.resetReadIndex(); }
    }

    public static Room room(HPacket p) {
        try {
            p.readBoolean();
            return new Room(p.readInteger(), p.readString());
        } catch (RuntimeException e) {
            return null;
        } finally { p.resetReadIndex(); }
    }

    /**
     * The head only, turned to the character's left (direction 2), big size so it stays sharp when scaled down. Asked
     * from the hotel being played (game-br.habbo.com → habbo.com.br): habbo.com refuses some clients.
     */
    public static String headUrl(String figure, String host) { return headUrl(figure, host, 2); }

    public static String headUrl(String figure, String host, int dir) {
        return "https://www." + site(host) + "/habbo-imaging/avatarimage?figure=" + URLEncoder.encode(figure, StandardCharsets.UTF_8)
                + "&headonly=1&size=l&direction=" + dir + "&head_direction=" + dir + "&gesture=sml";
    }

    /** The whole avatar, standing, turned to direction {@code dir} (0-7), big size. */
    public static String bodyUrl(String figure, String host, int dir) {
        return "https://www." + site(host) + "/habbo-imaging/avatarimage?figure=" + URLEncoder.encode(figure, StandardCharsets.UTF_8)
                + "&size=l&direction=" + dir + "&head_direction=" + dir + "&gesture=sml&action=std";
    }

    /** Clicking the head turns it all the way round, from the diagonal it rests at. */
    public static final int[] SPIN = {2, 3, 4, 5, 6, 7, 0, 1};

    static String site(String host) {
        String cc = host == null ? "" : host.replaceFirst("^game-([a-z]{2})\\.habbo\\.com$", "$1");
        return switch (cc) {
            case "br" -> "habbo.com.br";
            case "tr" -> "habbo.com.tr";
            case "es", "de", "fi", "fr", "it", "nl" -> "habbo." + cc;
            default -> "habbo.com";
        };
    }

    /** {x, y, width, height} of the pixels that are not fully transparent, or null when there are none. */
    public static int[] opaqueBounds(int[] argb, int w, int h) {
        int x0 = w, y0 = h, x1 = -1, y1 = -1;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if ((argb[y * w + x] >>> 24) != 0) {
                    x0 = Math.min(x0, x); x1 = Math.max(x1, x);
                    y0 = Math.min(y0, y); y1 = Math.max(y1, y);
                }
        return x1 < 0 ? null : new int[]{x0, y0, x1 - x0 + 1, y1 - y0 + 1};
    }
}
