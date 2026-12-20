package gbuild.ui;

import gbuild.assets.FurniVisuals.Drawn;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.BlendMode;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Popup;

import java.util.List;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;

/**
 * The stack tile ("lajota") chooser: a small button that stays in the header on every screen and opens a panel with
 * each stack tile drawn as the game draws it, how many of each the room has, and how the ghost follows steps.
 * Options use the same order as before: 0 automatic, 1 picked in the room, 2.. one size each.
 */
public final class TileMenu {

    /** One choice: its label, the furni class drawn for it (null: an icon instead) and its type id (0: none). */
    public record Option(String label, String cls, int typeId, String icon) {}

    public static final List<Option> OPTIONS = List.of(
            new Option("Automática", null, 0, "zap"),
            new Option("No quarto", null, 0, "pointer"),
            new Option("1x1", "tile_stackmagic", 4853, null),
            new Option("1x2", "tile_stackmagic1", 4930, null),
            new Option("2x2", "tile_stackmagic2", 4931, null),
            new Option("4x4", "tile_stackmagic4x4", 11854, null),
            new Option("6x6", "tile_stackmagic6x6", 11853, null),
            new Option("8x8", "tile_stackmagic8x8", 11855, null));

    private final Button button = new Button();
    private final Label buttonText = new Label();
    private final Canvas buttonPicture = new Canvas(26, 18);
    private final Popup popup = new Popup();
    private final Label info = new Label();
    private final ToggleGroup tiles = new ToggleGroup();
    private final ToggleGroup steps = new ToggleGroup();
    private final Canvas[] pictures = new Canvas[OPTIONS.size()];
    private final Label[] counts = new Label[OPTIONS.size()];

    private final Function<String, List<Drawn>> drawing;
    private final IntUnaryOperator inRoom;
    private final Supplier<String> status;
    private final Supplier<String> inUse;
    private int chosen = 0;
    private final javafx.beans.property.BooleanProperty showAuto = new javafx.beans.property.SimpleBooleanProperty(true);

    /**
     * @param drawing  the furni pictures of a class (null until loaded)
     * @param inRoom   how many stack tiles of a type the room has
     * @param status   one line on the stack tile in use
     * @param inUse    the class of the stack tile in use, for the button picture (null: none)
     * @param onChoose an option was picked (its index)
     * @param onSteps  0 the ghost keeps its height on steps, 1 it follows the floor
     */
    public TileMenu(Function<String, List<Drawn>> drawing, IntUnaryOperator inRoom, Supplier<String> status,
                    Supplier<String> inUse, IntConsumer onChoose, IntConsumer onSteps) {
        this.drawing = drawing;
        this.inRoom = inRoom;
        this.status = status;
        this.inUse = inUse;

        Node auto = Icons.of("zap", 14);
        auto.visibleProperty().bind(showAuto);
        StackPane current = new StackPane(buttonPicture, auto);
        HBox face = new HBox(6, current, buttonText, Icons.of("down", 12));
        face.setAlignment(Pos.CENTER_LEFT);
        button.setGraphic(face);
        button.getStyleClass().add("gb-tile-btn");
        button.setTooltip(new Tooltip("Lajota usada para mover, copiar e importar"));
        button.setOnAction(e -> toggle());

        GridPane grid = new GridPane();
        grid.setHgap(6);
        grid.setVgap(6);
        for (int i = 0; i < OPTIONS.size(); i++) {
            int index = i;
            Option o = OPTIONS.get(i);
            Node picture;
            if (o.cls() == null) {
                StackPane p = new StackPane(Icons.of(o.icon(), 20));
                p.setMinSize(58, 40);
                p.setPrefSize(58, 40);
                picture = p;
            } else {
                pictures[i] = new Canvas(58, 40);
                picture = pictures[i];
            }
            Label name = new Label(o.label());
            name.getStyleClass().add("gb-tile-name");
            counts[i] = new Label();
            counts[i].getStyleClass().add("gb-tile-count");
            VBox v = new VBox(1, picture, name, counts[i]);
            v.setAlignment(Pos.CENTER);
            ToggleButton t = new ToggleButton();
            t.setGraphic(v);
            t.setToggleGroup(tiles);
            t.setUserData(i);
            t.getStyleClass().add("gb-tile-option");
            t.setOnAction(e -> {
                if (!t.isSelected()) t.setSelected(true);
                chosen = index;
                onChoose.accept(index);
                refresh();
                if (index == 1) popup.hide();     // the next click goes to the game
            });
            grid.add(t, i % 4, i / 4);
        }

        ToggleButton keep = seg("Mantém a altura"), follow = seg("Acompanha o piso");
        keep.setSelected(true);
        keep.setOnAction(e -> { keep.setSelected(true); onSteps.accept(0); });
        follow.setOnAction(e -> { follow.setSelected(true); onSteps.accept(1); });
        HBox stepsBox = new HBox(2, keep, follow);
        Slide.block(stepsBox, keep, follow);
        stepsBox.getStyleClass().add("gb-segmented");

        Label title = new Label("Lajota");
        title.getStyleClass().add("gb-card-title");
        info.getStyleClass().add("gb-muted");
        info.setWrapText(true);
        Label stepsName = new Label("Em degraus");
        stepsName.getStyleClass().add("gb-setting-name");
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        HBox stepsRow = new HBox(8, stepsName, grow, stepsBox);
        stepsRow.setAlignment(Pos.CENTER_LEFT);
        stepsRow.getStyleClass().add("gb-ghost-line");

        VBox panel = new VBox(10, title, grid, info, stepsRow);
        panel.getStyleClass().addAll("gb-root", "gb-popup");
        panel.setMaxWidth(Region.USE_PREF_SIZE);
        popup.getContent().add(panel);
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);
        refresh();
    }

    public Node node() { return button; }

    /** Shows the option chosen elsewhere (a setting read at start), without calling back. */
    public void select(int index) {
        chosen = index;
        refresh();
    }

    /** Redraws pictures, counts and the status line; call after the room or the loaded pictures change. */
    public void refresh() {
        for (javafx.scene.control.Toggle t : tiles.getToggles())
            ((ToggleButton) t).setSelected((int) t.getUserData() == chosen);
        for (int i = 0; i < OPTIONS.size(); i++) {
            Option o = OPTIONS.get(i);
            if (pictures[i] != null) draw(pictures[i], o.cls(), o.typeId());
            if (o.typeId() != 0) {
                int n = inRoom.applyAsInt(o.typeId());
                counts[i].setText(n == 0 ? "nenhuma aqui" : n == 1 ? "1 no quarto" : n + " no quarto");
                counts[i].pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("none"), n == 0);
            } else counts[i].setText(i == 0 ? "a que couber" : "clique no jogo");
        }
        String s = status.get();
        info.setText(s == null ? "" : s);
        Option o = OPTIONS.get(chosen);
        buttonText.setText(chosen == 0 ? "Auto" : chosen == 1 ? "Escolhida" : o.label());
        String cls = inUse.get();
        int type = OPTIONS.stream().filter(x -> x.cls() != null && x.cls().equals(cls)).mapToInt(Option::typeId).findFirst().orElse(0);
        draw(buttonPicture, cls, type);
        showAuto.set(cls == null);
    }

    private void toggle() {
        if (popup.isShowing()) { popup.hide(); return; }
        refresh();
        Node panel = popup.getContent().get(0);
        if (button.getScene() != null) ((Region) panel).getStylesheets().setAll(button.getScene().getStylesheets());
        Bounds b = button.localToScreen(button.getBoundsInLocal());
        popup.show(button, b.getMinX(), b.getMaxY() + 6);
        Motion.drop(panel);
        // keep it inside the window: open to the left of the button when it would pass the right edge
        double w = ((Region) panel).getWidth();
        double right = button.getScene().getWindow().getX() + button.getScene().getWindow().getWidth();
        if (b.getMinX() + w > right - 8) popup.setX(Math.max(button.getScene().getWindow().getX() + 8, right - w - 8));
    }

    /** The furni picture scaled to fit the canvas; a flat outline of the right shape while it loads. */
    private void draw(Canvas c, String cls, int typeId) {
        GraphicsContext g = c.getGraphicsContext2D();
        double w = c.getWidth(), h = c.getHeight();
        g.clearRect(0, 0, w, h);
        List<Drawn> parts = cls == null ? null : drawing.apply(cls);
        if (parts != null && !parts.isEmpty()) {
            double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
            for (Drawn p : parts) {
                x0 = Math.min(x0, p.dx()); y0 = Math.min(y0, p.dy());
                x1 = Math.max(x1, p.dx() + p.image().getWidth()); y1 = Math.max(y1, p.dy() + p.image().getHeight());
            }
            double s = Math.min(1, Math.min((w - 2) / (x1 - x0), (h - 2) / (y1 - y0)));
            double ox = (w - (x1 - x0) * s) / 2 - x0 * s, oy = (h - (y1 - y0) * s) / 2 - y0 * s;
            g.setImageSmoothing(s < 1);
            for (Drawn p : parts) {
                g.setGlobalAlpha(p.alpha());
                g.setGlobalBlendMode(p.add() ? BlendMode.ADD : BlendMode.SRC_OVER);
                g.drawImage(p.image(), ox + p.dx() * s, oy + p.dy() * s, p.image().getWidth() * s, p.image().getHeight() * s);
            }
            g.setGlobalAlpha(1);
            g.setGlobalBlendMode(BlendMode.SRC_OVER);
            return;
        }
        if (typeId == 0) return;
        int[] d = gbuild.move.StackTiles.dims(typeId);
        int n = d[0] + d[1];
        double a = Math.min((w - 4) / n, (h - 4) / (n / 2.0));
        double ox = (w - n * a) / 2 + d[1] * a, oy = (h - n * a / 2) / 2;
        double[] xs = {ox, ox + d[0] * a, ox + (d[0] - d[1]) * a, ox - d[1] * a};
        double[] ys = {oy, oy + d[0] * a / 2, oy + n * a / 2, oy + d[1] * a / 2};
        g.setFill(Color.web("#2b2e35"));
        g.setStroke(Color.web("#4a4e58"));
        g.fillPolygon(xs, ys, 4);
        g.strokePolygon(xs, ys, 4);
    }

    private ToggleButton seg(String text) {
        ToggleButton t = new ToggleButton(text);
        t.setToggleGroup(steps);
        t.getStyleClass().add("gb-seg");
        return t;
    }

    /** Sets the steps choice shown (read from a setting) without calling back. */
    public void selectSteps(int index) {
        ((ToggleButton) steps.getToggles().get(index)).setSelected(true);
    }
}
