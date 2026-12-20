package gbuild.room;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A wall item location as Habbo writes it: ":w=x,y l=ox,oy l|r". */
public record WallLocation(int x, int y, int ox, int oy, boolean left) {

    private static final Pattern P = Pattern.compile(
            ":?w=\\s*(-?\\d+)\\s*,\\s*(-?\\d+)\\s+l=\\s*(-?\\d+)\\s*,\\s*(-?\\d+)\\s+([lrLR])");

    public static WallLocation parse(String s) {
        WallLocation w = tryParse(s);
        if (w == null) throw new IllegalArgumentException("bad wall location: " + s);
        return w;
    }

    public static WallLocation tryParse(String s) {
        if (s == null) return null;
        Matcher m = P.matcher(s.trim());
        if (!m.matches()) return null;
        return new WallLocation(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                Integer.parseInt(m.group(3)), Integer.parseInt(m.group(4)), m.group(5).equalsIgnoreCase("l"));
    }

    public String format() {
        return String.format(":w=%d,%d l=%d,%d %c", x, y, ox, oy, left ? 'l' : 'r');
    }

    public WallLocation step(int dx, int dy, int dox, int doy) {
        return new WallLocation(x + dx, y + dy, ox + dox, oy + doy, left);
    }

    public WallLocation withSide(boolean left) {
        return new WallLocation(x, y, ox, oy, left);
    }
}
