package gbuild.ui;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.RotateTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;
import javafx.scene.control.Labeled;
import javafx.scene.effect.ColorAdjust;
import javafx.util.Duration;

/**
 * The app's animations, all short (at most about 0.4 s) so they never slow the work down. One switch in the
 * settings turns them off; it is the app's own, so it wins over the Windows animation setting either way.
 * Switched off, every call puts the node straight into its final state.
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

    /** Grows a little while it fades in: a preset's picture. */
    public static void zoomIn(Node n) {
        stop(n, "zoom");
        if (!on) { n.setOpacity(1); n.setScaleX(1); n.setScaleY(1); return; }
        n.setOpacity(0);
        n.setScaleX(0.94);
        n.setScaleY(0.94);
        FadeTransition f = new FadeTransition(ms(240), n);
        f.setToValue(1);
        ScaleTransition s = new ScaleTransition(ms(240), n);
        s.setToX(1);
        s.setToY(1);
        s.setInterpolator(EASE);
        run(n, "zoom", new ParallelTransition(f, s));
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

    /** Shrinks away, then {@code after} (usually hiding it); the node is left at full size for next time. */
    public static void popOut(Node n, Runnable after) {
        stop(n, "scale");
        if (!on) { after.run(); n.setScaleX(1); n.setScaleY(1); return; }
        ScaleTransition s = new ScaleTransition(ms(170), n);
        s.setToX(0);
        s.setToY(0);
        s.setInterpolator(EASE);
        s.setOnFinished(e -> { after.run(); n.setScaleX(1); n.setScaleY(1); });
        run(n, "scale", s);
    }

    /** A quick bump: a number that changed. */
    public static void pop(Node n) {
        stop(n, "scale");
        n.setScaleX(1);
        n.setScaleY(1);
        if (!on) return;
        n.setScaleX(1.25);
        n.setScaleY(1.25);
        ScaleTransition s = new ScaleTransition(ms(260), n);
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

    /** Turns to {@code deg} with a spring: the pin leaning in when on. */
    public static void tilt(Node n, double deg) {
        stop(n, "rotate");
        if (!on) { n.setRotate(deg); return; }
        RotateTransition r = new RotateTransition(ms(300), n);
        r.setToAngle(deg);
        r.setInterpolator(SPRING);
        run(n, "rotate", r);
    }

    /** One turn of {@code deg} that ends where it started: the gear opening the settings. */
    public static void spin(Node n, double deg) {
        stop(n, "rotate");
        n.setRotate(0);
        if (!on) return;
        RotateTransition r = new RotateTransition(ms(420), n);
        r.setByAngle(deg);
        r.setInterpolator(EASE);
        r.setOnFinished(e -> n.setRotate(0));
        run(n, "rotate", r);
    }

    /** Lights up when it becomes ready to press: the main button. */
    public static void glow(Node n) {
        stop(n, "glow");
        if (!on) { n.setOpacity(1); n.setScaleX(1); n.setScaleY(1); return; }
        n.setOpacity(0.55);
        FadeTransition f = new FadeTransition(ms(260), n);
        f.setToValue(1);
        ScaleTransition up = new ScaleTransition(ms(140), n);
        up.setToX(1.03);
        up.setToY(1.03);
        ScaleTransition down = new ScaleTransition(ms(220), n);
        down.setToX(1);
        down.setToY(1);
        down.setInterpolator(SPRING);
        run(n, "glow", new ParallelTransition(f, new SequentialTransition(up, down)));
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

    /** Fades the old text out and the new one in: a status line. */
    public static void fadeText(Labeled l, String text) {
        if (text.equals(l.getText())) return;
        stop(l, "text");
        if (!on || l.getScene() == null || l.getText() == null || l.getText().isEmpty()) { l.setText(text); l.setOpacity(1); return; }
        FadeTransition out = new FadeTransition(ms(100), l);
        out.setToValue(0);
        out.setOnFinished(e -> l.setText(text));
        FadeTransition in = new FadeTransition(ms(150), l);
        in.setToValue(1);
        run(l, "text", new SequentialTransition(out, in));
    }
}
