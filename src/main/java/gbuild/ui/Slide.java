package gbuild.ui;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.Observable;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

import java.util.List;
import java.util.function.IntSupplier;

/**
 * The mark under the chosen tab (the yellow pill, the yellow line, the dark block of a switch row). It slides from
 * tab to tab of the same row; a row that just appeared gets it in place.
 */
public final class Slide {

    private final Region mark = new Region();
    private final boolean line;
    private String group;
    private int index = -1;
    private double x, w, y, h;
    private Timeline run;
    private final java.util.List<Runnable> detach = new java.util.ArrayList<>();

    /** {@code line}: a 2 px line at the bottom of the tab instead of a block behind it. */
    public Slide(String style, boolean line) {
        this.line = line;
        mark.getStyleClass().add(style);
        mark.setManaged(false);
        mark.setMouseTransparent(true);
    }

    public Region mark() { return mark; }

    double x() { return x; }

    double width() { return w; }

    /** True when going to tab {@code i} of row {@code g} is a slide (same row, another tab). */
    boolean slides(String g, int i) { return group != null && group.equals(g) && i != index && w > 0; }

    /** Puts the mark over a tab; false when it is already there. */
    boolean place(String g, int i, double tx, double tw, double ty, double th) {
        if (g.equals(group) && i == index && tx == x && tw == w && ty == y && th == h && run == null) return false;
        boolean animate = Motion.on() && slides(g, i);
        group = g;
        index = i;
        if (run != null) { run.stop(); run = null; }
        if (!animate) { set(tx, tw, ty, th); return true; }
        double fx = x, fw = w;
        SimpleDoubleProperty k = new SimpleDoubleProperty(0);
        k.addListener((o, a, b) -> { double t = b.doubleValue(); set(fx + (tx - fx) * t, fw + (tw - fw) * t, ty, th); });
        run = new Timeline(new KeyFrame(Motion.ms(230), new KeyValue(k, 1, Motion.EASE)));
        run.setOnFinished(e -> run = null);
        run.play();
        return true;
    }

    private void set(double nx, double nw, double ny, double nh) {
        x = nx;
        w = nw;
        y = ny;
        h = nh;
        mark.resizeRelocate(nx, ny, nw, nh);
    }

    /** A row of options with one chosen: a dark block slides behind the chosen one (kept with the first option). */
    public static void block(Pane row, javafx.scene.control.ToggleButton... options) {
        Slide s = (Slide) options[0].getProperties().computeIfAbsent("gb-seg-slide", k -> new Slide("gb-seg-mark", false));
        List<javafx.scene.control.ToggleButton> all = List.of(options);
        s.attach(row, "seg", all, () -> {
            for (int i = 0; i < options.length; i++) if (options[i].isSelected()) return i;
            return -1;
        }, all.stream().map(t -> (Observable) t.selectedProperty()).toArray(Observable[]::new));
    }

    /**
     * Puts the mark behind (or under) a row of tabs and keeps it on the chosen one, {@code chosen} giving its index
     * (-1: none). It follows the tabs when they move or resize and whenever one of {@code changes} changes.
     */
    public void attach(Pane host, String g, List<? extends Region> tabs, IntSupplier chosen, Observable... changes) {
        detach.forEach(Runnable::run);
        detach.clear();
        if (mark.getParent() instanceof Pane old) old.getChildren().remove(mark);
        host.getChildren().add(0, mark);
        Runnable update = () -> {
            int i = chosen.getAsInt();
            if (i < 0 || i >= tabs.size()) { mark.setVisible(false); index = -1; return; }
            Region t = tabs.get(i);
            if (t.getWidth() <= 0 || t.getParent() != host) return;
            mark.setVisible(true);
            if (line) place(g, i, t.getLayoutX(), t.getWidth(), t.getLayoutY() + t.getHeight() - 2, 2);
            else place(g, i, t.getLayoutX(), t.getWidth(), t.getLayoutY(), t.getHeight());
        };
        javafx.beans.InvalidationListener l = o -> update.run();
        java.util.List<Observable> watched = new java.util.ArrayList<>(java.util.List.of(changes));
        for (Region t : tabs) watched.addAll(java.util.List.of(t.layoutXProperty(), t.layoutYProperty(), t.widthProperty(), t.heightProperty()));
        for (Observable o : watched) { o.addListener(l); detach.add(() -> o.removeListener(l)); }
        update.run();
    }
}
