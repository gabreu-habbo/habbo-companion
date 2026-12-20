package gbuild.ui;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;
import javafx.scene.effect.ColorAdjust;
import javafx.util.Duration;

/**
 * The app's animations, all short (at most about 0.4 s) so they never slow the work down. One switch in the
 * settings turns them off; it is the app's own, so it wins over the Windows animation setting either way.
 * Switched off, every call puts the node straight into its final state. Only what helps reading the app moves:
 * tab marks, switches, pressed buttons and keys, menus and notices; screens change at once.
 */
public final class Motion {

    private static volatile boolean on = true;

    private Motion() { }

    public static void setOn(boolean b) { on = b; }

    public static boolean on() { return on; }

    /** Passes the target a little and settles back: a soft spring. */
    public static final Interpolator SPRING = new Interpolator() {
        @Override protected double curve(double t) {
            double c1 = 1.70158, c3 = c1 + 1, u = t - 1;
            return 1 + c3 * u * u * u + c1 * u * u;
        }
    };

    /** Fast start, gentle stop. */
    public static final Interpolator EASE = Interpolator.SPLINE(0.2, 0.8, 0.2, 1);

    static Duration ms(double v) { return Duration.millis(v); }

    /** Stops the animation of this kind still running on the node, then runs the new one. */
    private static void run(Node n, String kind, Animation a) {
        Object was = n.getProperties().put("gb-motion-" + kind, a);
        if (was instanceof Animation old) old.stop();
        a.play();
    }

    private static void stop(Node n, String kind) {
        Object was = n.getProperties().remove("gb-motion-" + kind);
        if (was instanceof Animation old) old.stop();
    }

    /** Comes in sliding from (dx, dy) while it fades in: a new screen, a drawer. */
    public static void enter(Node n, double dx, double dy) {
        stop(n, "enter");
        if (!on) { n.setOpacity(1); n.setTranslateX(0); n.setTranslateY(0); return; }
        n.setOpacity(0);
        n.setTranslateX(dx);
        n.setTranslateY(dy);
        // only the axes that move are animated, so a shake along x can run at the same time as a rise along y
        java.util.List<KeyValue> end = new java.util.ArrayList<>(java.util.List.of(new KeyValue(n.opacityProperty(), 1, EASE)));
        if (dx != 0) end.add(new KeyValue(n.translateXProperty(), 0, EASE));
        if (dy != 0) end.add(new KeyValue(n.translateYProperty(), 0, EASE));
        run(n, "enter", new Timeline(new KeyFrame(ms(220), end.toArray(KeyValue[]::new))));
    }

    /** A notice comes up from below the bar: it rises, grows into place and settles with a soft spring. */
    public static void toastIn(Node n) {
        stop(n, "toast");
        if (!on) { rest(n); return; }
        n.setOpacity(0);
        n.setTranslateY(22);
        n.setScaleX(0.86);
        n.setScaleY(0.86);
        run(n, "toast", new Timeline(
                new KeyFrame(ms(200), new KeyValue(n.opacityProperty(), 1, EASE)),
                new KeyFrame(ms(420), new KeyValue(n.translateYProperty(), 0, SPRING),
                        new KeyValue(n.scaleXProperty(), 1, SPRING), new KeyValue(n.scaleYProperty(), 1, SPRING))));
    }

    /** A new notice over the one shown: a small bump, so the change is seen. */
    public static void bump(Node n) {
        stop(n, "toast");
        rest(n);
        if (!on) return;
        n.setScaleX(0.94);
        n.setScaleY(0.94);
        run(n, "toast", new Timeline(new KeyFrame(ms(280),
                new KeyValue(n.scaleXProperty(), 1, SPRING), new KeyValue(n.scaleYProperty(), 1, SPRING))));
    }

    /** A notice goes back down and fades, then {@code after} (hiding it); it is left at rest for next time. */
    public static void toastOut(Node n, Runnable after) {
        stop(n, "toast");
        if (!on) { after.run(); rest(n); return; }
        Timeline t = new Timeline(new KeyFrame(ms(200), new KeyValue(n.opacityProperty(), 0, EASE),
                new KeyValue(n.translateYProperty(), 12, EASE),
                new KeyValue(n.scaleXProperty(), 0.94, EASE), new KeyValue(n.scaleYProperty(), 0.94, EASE)));
        t.setOnFinished(e -> { after.run(); rest(n); });
        run(n, "toast", t);
    }

    private static void rest(Node n) {
        n.setOpacity(1);
        n.setTranslateY(0);
        n.setScaleX(1);
        n.setScaleY(1);
    }

    /** Drops open from the button above it: a menu. */
    public static void drop(Node n) {
        stop(n, "drop");
        if (!on) { n.setOpacity(1); n.setTranslateY(0); n.setScaleX(1); n.setScaleY(1); return; }
        n.setOpacity(0);
        n.setTranslateY(-6);
        n.setScaleX(0.97);
        n.setScaleY(0.97);
        run(n, "drop", new Timeline(new KeyFrame(ms(180),
                new KeyValue(n.opacityProperty(), 1, EASE), new KeyValue(n.translateYProperty(), 0, EASE),
                new KeyValue(n.scaleXProperty(), 1, EASE), new KeyValue(n.scaleYProperty(), 1, EASE))));
    }

    /**
     * Wires the whole window: every button shrinks a little while pressed and springs back, and the keys of the
     * arrow pads light up when used.
     */
    public static void install(javafx.scene.Scene scene) {
        Node[] held = {null};
        scene.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
            if (e.getButton() != javafx.scene.input.MouseButton.PRIMARY) return;
            Node b = button(e.getTarget());
            if (b == null || b.isDisabled()) return;
            held[0] = b;
            press(b, true);
        });
        scene.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> {
            if (held[0] != null) { press(held[0], false); held[0] = null; }
        });
        scene.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            if (e.getTarget() instanceof Node n && n.getStyleClass().contains("gb-key")) flash(n);
        });
    }

    /** The button the target is part of; tabs are left out (their mark already moves). */
    private static Node button(Object target) {
        for (Node n = target instanceof Node t ? t : null; n != null; n = n.getParent()) {
            if (n instanceof javafx.scene.control.ButtonBase) {
                java.util.List<String> c = n.getStyleClass();
                return c.contains("gb-main-tab") || c.contains("gb-sub-tab") || c.contains("gb-switch") ? null : n;
            }
        }
        return null;
    }

    /** Springs in from nothing: a badge that appears. */
    public static void popIn(Node n) {
        stop(n, "scale");
        if (!on) { n.setScaleX(1); n.setScaleY(1); return; }
        n.setScaleX(0);
        n.setScaleY(0);
        ScaleTransition s = new ScaleTransition(ms(320), n);
        s.setToX(1);
        s.setToY(1);
        s.setInterpolator(SPRING);
        run(n, "scale", s);
    }

    /** A button pressed down shrinks a little; let go, it springs back. */
    public static void press(Node n, boolean down) {
        stop(n, "press");
        if (!on) { n.setScaleX(1); n.setScaleY(1); return; }
        ScaleTransition s = new ScaleTransition(ms(down ? 90 : 220), n);
        s.setToX(down ? 0.95 : 1);
        s.setToY(down ? 0.95 : 1);
        s.setInterpolator(down ? EASE : SPRING);
        run(n, "press", s);
    }

    /** Lights up and fades back: a key of the arrow pads. */
    public static void flash(Node n) {
        if (!on) return;
        if (n.getEffect() != null && !(n.getProperties().get("gb-motion-flash") instanceof Animation)) return;
        ColorAdjust c = new ColorAdjust();
        c.setBrightness(0.35);
        n.setEffect(c);
        Timeline t = new Timeline(new KeyFrame(ms(300), new KeyValue(c.brightnessProperty(), 0, EASE)));
        t.setOnFinished(e -> { if (n.getEffect() == c) n.setEffect(null); });
        run(n, "flash", t);
    }

    /** A short shake: an error. */
    public static void shake(Node n) {
        stop(n, "shake");
        if (!on) return;
        double x = n.getTranslateX();
        Timeline t = new Timeline(
                new KeyFrame(ms(0), new KeyValue(n.translateXProperty(), x)),
                new KeyFrame(ms(70), new KeyValue(n.translateXProperty(), x - 6)),
                new KeyFrame(ms(150), new KeyValue(n.translateXProperty(), x + 5)),
                new KeyFrame(ms(230), new KeyValue(n.translateXProperty(), x - 3)),
                new KeyFrame(ms(320), new KeyValue(n.translateXProperty(), x, EASE)));
        run(n, "shake", t);
    }

    /** Moves along x: the knob of a switch. */
    public static void slideX(Node n, double x) {
        stop(n, "slide");
        if (!on) { n.setTranslateX(x); return; }
        TranslateTransition t = new TranslateTransition(ms(170), n);
        t.setToX(x);
        t.setInterpolator(EASE);
        run(n, "slide", t);
    }
}
