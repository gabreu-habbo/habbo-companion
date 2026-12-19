package gbuild.character;

import java.util.regex.Pattern;

/** A look as the game stores it: gender (M/F) and figure string ("hr-115-42.hd-195-19..."). */
public record Look(String name, String gender, String figure) {

    private static final Pattern FIGURE = Pattern.compile("[a-z]{2}-\\d+(-\\d+)*(\\.[a-z]{2}-\\d+(-\\d+)*)*");

    public static boolean validFigure(String f) { return f != null && f.length() <= 400 && FIGURE.matcher(f).matches(); }

    public static String gender(String g) { return g != null && g.trim().toUpperCase().startsWith("F") ? "F" : "M"; }
}
