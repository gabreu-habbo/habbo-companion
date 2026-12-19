package gbuild.ui;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

import java.util.Map;

/**
 * Line icons drawn as SVG paths on a 24×24 grid (stroke only, round ends), so they stay sharp at any size and take
 * their color from CSS (.gb-ico): a button's icon follows its state (hover, selected, primary).
 */
public final class Icons {

    private static final Map<String, String[]> PATHS = Map.ofEntries(
            Map.entry("move", new String[]{"M5 9l-3 3 3 3", "M9 5l3-3 3 3", "M15 19l-3 3-3-3", "M19 9l3 3-3 3", "M2 12h20", "M12 2v20"}),
            Map.entry("copy", new String[]{"M9 9h11v11H9z", "M5 15H4V4h11v1"}),
            Map.entry("frame", new String[]{"M3 3h18v18H3z", "M21 15l-5-5L5 21", "M9 7.5a1.5 1.5 0 1 0 0.01 0"}),
            Map.entry("download", new String[]{"M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "M7 10l5 5 5-5", "M12 15V3"}),
            Map.entry("upload", new String[]{"M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "M17 8l-5-5-5 5", "M12 3v12"}),
            Map.entry("blocks", new String[]{"M3 3h8v8H3z", "M13 3h8v8h-8z", "M3 13h8v8H3z", "M13 13h8v8h-8z"}),
            Map.entry("package", new String[]{"M21 8l-9-5-9 5v8l9 5 9-5z", "M3 8l9 5 9-5", "M12 13v8"}),
            Map.entry("pointer", new String[]{"M4 4l7 17 2.5-7.5L21 11z"}),
            Map.entry("area", new String[]{"M4 7V4h3", "M17 4h3v3", "M20 17v3h-3", "M7 20H4v-3", "M10 4h4", "M10 20h4", "M4 10v4", "M20 10v4"}),
            Map.entry("ghost", new String[]{"M12 3a7 7 0 0 0-7 7v11l2.5-2 2.3 2 2.2-2 2.2 2 2.3-2 2.5 2V10a7 7 0 0 0-7-7z", "M9.5 10h.01", "M14.5 10h.01"}),
            Map.entry("trash", new String[]{"M3 6h18", "M8 6V4h8v2", "M19 6l-1 14H6L5 6", "M10 11v6", "M14 11v6"}),
            Map.entry("eraser", new String[]{"M7 21l-4-4a2 2 0 0 1 0-2.8L13.2 4a2 2 0 0 1 2.8 0l4.2 4.2a2 2 0 0 1 0 2.8L10 21", "M22 21H7", "M6 12l7 7"}),
            Map.entry("check", new String[]{"M20 6L9 17l-5-5"}),
            Map.entry("x", new String[]{"M18 6L6 18", "M6 6l12 12"}),
            Map.entry("stop", new String[]{"M7 7h10v10H7z"}),
            Map.entry("undo", new String[]{"M9 14L4 9l5-5", "M4 9h10.5a5.5 5.5 0 0 1 0 11H11"}),
            Map.entry("cw", new String[]{"M21 12a9 9 0 1 1-2.6-6.4L21 8", "M21 3v5h-5"}),
            Map.entry("ccw", new String[]{"M3 12a9 9 0 1 0 2.6-6.4L3 8", "M3 3v5h5"}),
            Map.entry("eye", new String[]{"M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z", "M12 9a3 3 0 1 0 0.01 0"}),
            Map.entry("gear", new String[]{"M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z",
                    "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"}),
            Map.entry("lock", new String[]{"M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2z", "M7 11V7a5 5 0 0 1 10 0v4"}),
            Map.entry("pin", new String[]{"M12 17v5", "M9 4h6", "M10 4v6l-3 4h10l-3-4V4"}),
            Map.entry("refresh", new String[]{"M3 12a9 9 0 0 1 15.4-6.4L21 8", "M21 3v5h-5", "M21 12a9 9 0 0 1-15.4 6.4L3 16", "M8 16H3v5"}),
            Map.entry("save", new String[]{"M5 3h11l5 5v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z", "M17 21v-8H7v8", "M7 3v5h8"}),
            Map.entry("grid", new String[]{"M3 3h18v18H3z", "M3 9h18", "M3 15h18", "M9 3v18", "M15 3v18"}),
            Map.entry("clipboard", new String[]{"M9 4h6v3H9z", "M15 5h3a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1h3"}),
            Map.entry("home", new String[]{"M3 10l9-7 9 7v11H3z", "M9 21v-6h6v6"}),
            Map.entry("mappin", new String[]{"M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0z", "M12 7a3 3 0 1 0 0.01 0"}),
            Map.entry("target", new String[]{"M12 3a9 9 0 1 0 0.01 0", "M12 8a4 4 0 1 0 0.01 0", "M12 1v4", "M12 19v4", "M1 12h4", "M19 12h4"}),
            Map.entry("zap", new String[]{"M13 2L4 14h7l-1 8 9-12h-7z"}),
            Map.entry("place", new String[]{"M12 3v12", "M7 10l5 5 5-5", "M4 21h16"}),
            Map.entry("arrow", new String[]{"M12 19V5", "M6 11l6-6 6 6"}),
            Map.entry("up", new String[]{"M6 15l6-6 6 6"}),
            Map.entry("down", new String[]{"M6 9l6 6 6-6"}),
            Map.entry("back", new String[]{"M15 18l-6-6 6-6"}),
            Map.entry("list", new String[]{"M8 6h13", "M8 12h13", "M8 18h13", "M3 6h.01", "M3 12h.01", "M3 18h.01"}),
            Map.entry("layers", new String[]{"M12 2l10 5-10 5L2 7z", "M2 17l10 5 10-5", "M2 12l10 5 10-5"}),
            Map.entry("square", new String[]{"M4 4h16v16H4z", "M4 12h16", "M12 4v16"}),
            Map.entry("alert", new String[]{"M10.3 3.9L1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z", "M12 9v4", "M12 17h.01"}),
            Map.entry("info", new String[]{"M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18z", "M12 16v-4", "M12 8h.01"}),
            Map.entry("xcircle", new String[]{"M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18z", "M15 9l-6 6", "M9 9l6 6"}),
            Map.entry("checkcircle", new String[]{"M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18z", "M8 12l3 3 5-6"}),
            Map.entry("shirt", new String[]{"M8 3L3 6l2 4 3-1v12h8V9l3 1 2-4-5-3a4 4 0 0 1-8 0z"}),
            Map.entry("smile", new String[]{"M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18z", "M8 14s1.5 2 4 2 4-2 4-2", "M9 9h.01", "M15 9h.01"}),
            Map.entry("users", new String[]{"M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8z", "M1 21a8 8 0 0 1 16 0", "M16 3.5a4 4 0 0 1 0 7.5", "M19 14a7 7 0 0 1 4 7"}),
            Map.entry("user", new String[]{"M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8z", "M4 21a8 8 0 0 1 16 0"}),
            Map.entry("crop", new String[]{"M6 2v14a2 2 0 0 0 2 2h14", "M18 22V8a2 2 0 0 0-2-2H2"}),
            Map.entry("inventory", new String[]{"M4 9h16v11H4z", "M3 5h18v4H3z", "M10 13h4"}),
            Map.entry("builders", new String[]{"M3 5h18v15H3z", "M3 10h18", "M3 15h18", "M9 5v5", "M15 5v5", "M12 10v5", "M7 15v5", "M17 15v5"}),
            Map.entry("outline", new String[]{"M4 4h16v16H4z", "M9 9h6v6H9z"}),
            Map.entry("filter", new String[]{"M3 5h18l-7 8.5V19l-4 2v-7.5z"}),
            Map.entry("paste", new String[]{"M9 4h6v3H9z", "M15 5h3a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1h3", "M12 11v6", "M9 14l3 3 3-3"}),
            Map.entry("flipx", new String[]{"M12 3v18", "M9 7L3 17h6z", "M15 7l6 10h-6z"}),
            Map.entry("flipy", new String[]{"M3 12h18", "M7 9l10-6v6z", "M7 15l10 6v-6z"}),
            Map.entry("pixel", new String[]{"M10 10h4v4h-4z", "M12 3v3", "M12 18v3", "M3 12h3", "M18 12h3"}),
            Map.entry("mobi", new String[]{"M21 8l-9-5-9 5v8l9 5 9-5z", "M3 8l9 5 9-5", "M12 13v8", "M7.5 5.5l9 5v3.5"}),
            Map.entry("lajota", new String[]{"M12 5l9.5 4.75L12 14.5 2.5 9.75z", "M2.5 9.75v3.5L12 18l9.5-4.75v-3.5", "M12 14.5V18"}),
            Map.entry("board", new String[]{"M9 3h6v3H9z", "M15 4.5h3.5v16.5h-13V4.5H9", "M9 11h6", "M9 15h4"}),
            Map.entry("sparkle", new String[]{"M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z", "M19 16l.8 2.2L22 19l-2.2.8L19 22l-.8-2.2L16 19l2.2-.8z"}),
            Map.entry("clock", new String[]{"M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18z", "M12 7v5l3 2"}),
            Map.entry("bell", new String[]{"M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9", "M13.7 21a2 2 0 0 1-3.4 0"}),
            Map.entry("bubble", new String[]{"M21 12a8 8 0 0 1-11.8 7L3 21l2-6.2A8 8 0 1 1 21 12z", "M4 4l16 16"}),
            Map.entry("chat", new String[]{"M21 12a8 8 0 0 1-11.8 7L3 21l2-6.2A8 8 0 1 1 21 12z"}),
            Map.entry("chevr", new String[]{"M9 6l6 6-6 6"}),
            Map.entry("chev", new String[]{"M6 9l6 6 6-6"}),
            Map.entry("keyboard", new String[]{"M2 6h20v12H2z", "M6 10h.01", "M10 10h.01", "M14 10h.01", "M18 10h.01", "M7 14h10"}),
            Map.entry("hand", new String[]{"M7 11V6a2 2 0 0 1 4 0v4", "M11 10V4a2 2 0 0 1 4 0v6", "M15 10V6a2 2 0 0 1 4 0v8a7 7 0 0 1-14 0v-2a2 2 0 0 1 4 0"}),
            Map.entry("heart", new String[]{"M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1-1.1a5.5 5.5 0 0 0-7.8 7.8L12 21l8.8-8.6a5.5 5.5 0 0 0 0-7.8z"}),
            Map.entry("laugh", new String[]{"M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z", "M7 13h10a5 5 0 0 1-10 0z", "M9 9h.01", "M15 9h.01"}),
            Map.entry("thumb", new String[]{"M7 10v11H3V10z", "M7 10l4-8a3 3 0 0 1 3 3v4h6a2 2 0 0 1 2 2.3l-1.4 8A2 2 0 0 1 18.6 21H7"}),
            Map.entry("moon", new String[]{"M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z"}),
            Map.entry("chair", new String[]{"M7 21v-5", "M17 21v-5", "M5 16h14", "M7 16V4h10v12"}),
            Map.entry("music", new String[]{"M9 18V5l12-2v13", "M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0z", "M21 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0z"}),
            Map.entry("skull", new String[]{"M12 3a8 8 0 0 0-5 14.2V20h10v-2.8A8 8 0 0 0 12 3z", "M9 12h.01", "M15 12h.01", "M10 20v-2", "M14 20v-2"}),
            Map.entry("ball", new String[]{"M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z", "M12 7l4 3-1.5 5h-5L8 10z"}),
            Map.entry("excl", new String[]{"M12 4v10", "M12 19h.01"}),
            Map.entry("wall", new String[]{"M3 4h18v16H3z", "M3 10h18", "M3 16h18", "M9 4v6", "M15 10v6", "M9 16v4"}),
            Map.entry("plus", new String[]{"M12 5v14", "M5 12h14"}),
            Map.entry("minus", new String[]{"M5 12h14"}),
            Map.entry("eyeoff", new String[]{"M3 3l18 18", "M10.6 6.1A10 10 0 0 1 12 6c6 0 10 6 10 6a17 17 0 0 1-3 3.6", "M6.6 6.6C3.8 8.4 2 12 2 12s4 6 10 6a9 9 0 0 0 5.4-1.6"}),
            Map.entry("row", new String[]{"M3 8h5v8H3z", "M10 8h4v8h-4z", "M16 8h5v8h-5z"}),
            Map.entry("hash", new String[]{"M4 9h16", "M4 15h16", "M10 3L8 21", "M16 3l-2 18"}),
            Map.entry("typing", new String[]{"M21 12a8 8 0 0 1-11.8 7L3 21l2-6.2A8 8 0 1 1 21 12z", "M8 12h.01", "M12 12h.01", "M16 12h.01"}));

    private Icons() {}

    /** Icon {@code name} at {@code size} px, turned by {@code degrees}. */
    public static Node of(String name, double size, double degrees) {
        String[] paths = PATHS.get(name);
        if (paths == null) throw new IllegalArgumentException("no icon " + name);
        Group g = new Group();
        for (String d : paths) {
            SVGPath p = new SVGPath();
            p.setContent(d);
            p.getStyleClass().add("gb-ico");
            g.getChildren().add(p);
        }
        double k = size / 24.0;
        g.setScaleX(k);
        g.setScaleY(k);
        g.setRotate(degrees);
        StackPane box = new StackPane(new Group(g));
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.getStyleClass().add("gb-ico-box");
        box.setMouseTransparent(true);
        return box;
    }

    public static Node of(String name, double size) { return of(name, size, 0); }

    public static Node of(String name) { return of(name, 16, 0); }

    public static boolean has(String name) { return PATHS.containsKey(name); }
}
