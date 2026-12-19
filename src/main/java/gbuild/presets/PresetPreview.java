package gbuild.presets;

import extension.tools.presetconfig.PresetConfig;
import gbuild.assets.FurniVisuals;
import javafx.geometry.VPos;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.BlendMode;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Importar's maquete: the chosen preset in Habbo's isometric view, each furni drawn with the game's own pictures
 * (its direction, color and offsets), see-through like the ghost; a block in its kind's color until the pictures
 * arrive. The wheel zooms, dragging moves it, a double click fits it again. Only shows; it selects nothing.
 */
public class PresetPreview extends Canvas {

    static final Map<PresetIso.Kind, Color> COLORS = new EnumMap<>(Map.of(
            PresetIso.Kind.FURNI, Color.web("#9aa1ad"),
            PresetIso.Kind.TRIGGER, Color.web("#e0b84a"),
            PresetIso.Kind.EFFECT, Color.web("#4a90e2"),
            PresetIso.Kind.CONDITION, Color.web("#5cb85c"),
            PresetIso.Kind.EXTRA, Color.web("#b06ad9"),
            PresetIso.Kind.SELECTOR, Color.web("#e8833a"),
            PresetIso.Kind.VARIABLE, Color.web("#3fbfbf")));
    private static final double MAX_SCALE = 1.5;

    private List<PresetIso.Box> boxes = List.of();
    private String empty = "Escolha um preset";
    private BiFunction<String, Integer, List<FurniVisuals.Drawn>> pictures = (c, d) -> null;
    private BiFunction<String, Integer, Boolean> underlay = (c, d) -> false;
    private double zoom = 1, panX, panY, dragX, dragY;

    public PresetPreview(double w, double h) {
        super(w, h);
        getStyleClass().add("gb-preview");
        Rectangle clip = new Rectangle(w, h);
        clip.setArcWidth(10);
        clip.setArcHeight(10);
        setClip(clip);
        Tooltip.install(this, new Tooltip("Role para aproximar · arraste para mover · clique duplo ajusta"));
        setOnScroll(e -> {
            if (boxes.isEmpty() || e.getDeltaY() == 0) return;
            double f = e.getDeltaY() > 0 ? 1.25 : 0.8, fit = fitScale();
            double z = Math.max(1, Math.min(Math.max(1, MAX_SCALE / fit), zoom * f));
            f = z / zoom;
            panX += (e.getX() - getWidth() / 2 - panX) * (1 - f);
            panY += (e.getY() - getHeight() / 2 - panY) * (1 - f);
            zoom = z;
            if (zoom == 1) { panX = 0; panY = 0; }
            draw();
        });
        setOnMousePressed(e -> { dragX = e.getX(); dragY = e.getY(); setCursor(Cursor.CLOSED_HAND); });
        setOnMouseDragged(e -> {
            panX += e.getX() - dragX;
            panY += e.getY() - dragY;
            dragX = e.getX();
            dragY = e.getY();
            draw();
        });
        setOnMouseReleased(e -> setCursor(Cursor.DEFAULT));
        setOnMouseClicked(e -> { if (e.getClickCount() == 2) { zoom = 1; panX = 0; panY = 0; draw(); } });
        draw();
    }

    /** Where the furni pictures come from: (class, direction) → pictures, null until read; and which lie underneath. */
    public void setPictures(BiFunction<String, Integer, List<FurniVisuals.Drawn>> pictures, BiFunction<String, Integer, Boolean> underlay) {
        this.pictures = pictures;
        this.underlay = underlay;
    }

    /** Draws again (pictures arrived). */
    public void redraw() { draw(); }

    public void show(PresetConfig cfg, Function<String, int[]> dims) { show(cfg, dims, c -> true); }

    public void show(PresetConfig cfg, Function<String, int[]> dims, java.util.function.Predicate<String> known) {
        boxes = cfg == null ? List.of() : PresetIso.boxes(cfg, dims, known);
        empty = cfg == null ? "Escolha um preset" : "Preset vazio";
        zoom = 1;
        panX = 0;
        panY = 0;
        draw();
    }

    public void clear(String message) {
        boxes = List.of();
        empty = message;
        draw();
    }

    private double[] bounds() {
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (PresetIso.Box b : boxes)
            for (double[] p : corners(b)) {
                minX = Math.min(minX, p[0]); maxX = Math.max(maxX, p[0]);
                minY = Math.min(minY, p[1]); maxY = Math.max(maxY, p[1]);
            }
        return new double[]{minX, minY, maxX, maxY};
    }

    private double fitScale() {
        double[] r = bounds();
        double pad = 14;
        return Math.min(1.0, Math.min((getWidth() - 2 * pad) / Math.max(1, r[2] - r[0]), (getHeight() - 2 * pad) / Math.max(1, r[3] - r[1])));
    }

    private void draw() {
        GraphicsContext g = getGraphicsContext2D();
        double w = getWidth(), h = getHeight();
        g.clearRect(0, 0, w, h);
        g.setFill(Color.web("#101115"));
        g.fillRect(0, 0, w, h);
        if (boxes.isEmpty()) {
            g.setFill(Color.web("#6b717c"));
            g.setTextAlign(TextAlignment.CENTER);
            g.setTextBaseline(VPos.CENTER);
            g.fillText(empty, w / 2, h / 2);
            return;
        }
        double[] r = bounds();
        double fit = fitScale(), s = fit * zoom;
        double fx = (w - (r[2] - r[0]) * fit) / 2 - r[0] * fit, fy = (h - (r[3] - r[1]) * fit) / 2 - r[1] * fit;
        double ox = w / 2 + (fx - w / 2) * zoom + panX, oy = h / 2 + (fy - h / 2) * zoom + panY;

        g.setLineWidth(1);
        java.util.Set<Long> floor = new java.util.HashSet<>();      // the squares the preset covers, drawn once
        for (PresetIso.Box b : boxes)
            for (int x = b.x(); x < b.x() + b.w(); x++)
                for (int y = b.y(); y < b.y() + b.h(); y++)
                    if (floor.add(((long) x << 32) | (y & 0xffffffffL)))
                        fill(g, face(x, y, 1, 1, 0, s, ox, oy), Color.web("#1e2026"), Color.web("#2a2d35"));

        List<PresetIso.Box> order = new ArrayList<>(boxes.size());   // floors and rugs first, as the game does
        for (PresetIso.Box b : boxes) if (underlay.apply(b.cls(), b.dir())) order.add(b);
        for (PresetIso.Box b : boxes) if (!underlay.apply(b.cls(), b.dir())) order.add(b);
        for (PresetIso.Box b : order) {
            List<FurniVisuals.Drawn> parts = pictures.apply(b.cls(), b.dir());
            if (parts != null && !parts.isEmpty()) {
                double[] a = PresetIso.anchor(b.x(), b.y(), b.z());
                for (FurniVisuals.Drawn p : parts) {
                    g.setGlobalAlpha(0.85 * p.alpha());
                    g.setGlobalBlendMode(p.add() ? BlendMode.ADD : BlendMode.SRC_OVER);
                    g.drawImage(p.image(), ox + (a[0] + p.dx()) * s, oy + (a[1] + p.dy()) * s,
                            p.image().getWidth() * s, p.image().getHeight() * s);
                }
                g.setGlobalBlendMode(BlendMode.SRC_OVER);
                g.setGlobalAlpha(1);
            } else {                                           // not read yet: a see-through block in its color
                Color c = COLORS.get(b.kind());
                double[][] top = face(b.x(), b.y(), b.w(), b.h(), b.z(), s, ox, oy);
                double[][] up = face(b.x(), b.y(), b.w(), b.h(), b.z() + b.height(), s, ox, oy);
                g.setGlobalAlpha(0.55);
                fill(g, new double[][]{up[3], up[2], top[2], top[3]}, c.deriveColor(0, 1, 0.7, 1), c.deriveColor(0, 1, 0.5, 1));
                fill(g, new double[][]{up[1], up[2], top[2], top[1]}, c.deriveColor(0, 1, 0.55, 1), c.deriveColor(0, 1, 0.45, 1));
                fill(g, up, c, c.deriveColor(0, 1, 0.6, 1));
                g.setGlobalAlpha(1);
            }
        }
    }

    private static double[][] face(int x, int y, int w, int h, double z, double s, double ox, double oy) {
        double[][] pts = {PresetIso.screen(x, y, z), PresetIso.screen(x + w, y, z),
                PresetIso.screen(x + w, y + h, z), PresetIso.screen(x, y + h, z)};
        for (double[] p : pts) { p[0] = ox + p[0] * s; p[1] = oy + p[1] * s; }
        return pts;
    }

    private static List<double[]> corners(PresetIso.Box b) {
        double zt = b.z() + b.height();
        return List.of(PresetIso.screen(b.x(), b.y(), zt), PresetIso.screen(b.x() + b.w(), b.y(), zt),
                PresetIso.screen(b.x() + b.w(), b.y() + b.h(), b.z()), PresetIso.screen(b.x(), b.y() + b.h(), b.z()),
                PresetIso.screen(b.x() + b.w(), b.y() + b.h(), zt));
    }

    private static void fill(GraphicsContext g, double[][] pts, Color fill, Color stroke) {
        double[] xs = new double[pts.length], ys = new double[pts.length];
        for (int i = 0; i < pts.length; i++) { xs[i] = pts[i][0]; ys[i] = pts[i][1]; }
        g.setFill(fill);
        g.fillPolygon(xs, ys, pts.length);
        g.setStroke(stroke);
        g.strokePolygon(xs, ys, pts.length);
    }
}
