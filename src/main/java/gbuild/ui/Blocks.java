package gbuild.ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** The building blocks every screen is made of (same look everywhere: styles.css). */
public final class Blocks {

    private Blocks() { }

    /** A titled block of the screen; {@code right} goes at the end of the title line. */
    public static VBox card(String title, Node right, Node... body) {
        HBox head = head(title, right);
        VBox v = new VBox(8, head);
        v.getChildren().addAll(body);
        v.getStyleClass().add("gb-card");
        return v;
    }

    /** A section title line (uppercase, bold) with {@code right} at its end. */
    public static HBox head(String title, Node right) {
        Label t = new Label(title.toUpperCase(java.util.Locale.ROOT));
        t.getStyleClass().add("gb-card-title");
        HBox head = right == null ? new HBox(t) : new HBox(8, t, grow(), right);
        head.setAlignment(Pos.CENTER_LEFT);
        head.setMinHeight(24);
        return head;
    }

    /** One setting: icon, name (and a line under it), and its control at the end (a {@link Switch}, a chip…). */
    public static HBox option(String icon, String name, String sub, Node control) {
        Label n = new Label(name);
        n.getStyleClass().add("gb-option-name");
        VBox text = new VBox(1, n);
        text.setAlignment(Pos.CENTER_LEFT);
        if (sub != null) {
            Label s = new Label(sub);
            s.getStyleClass().add("gb-option-sub");
            s.setWrapText(true);
            text.getChildren().add(s);
        }
        HBox.setHgrow(text, Priority.ALWAYS);
        text.setMaxWidth(Double.MAX_VALUE);
        HBox h = icon == null ? new HBox(12, text, control) : new HBox(12, Icons.of(icon, 18), text, control);
        h.setAlignment(Pos.CENTER_LEFT);
        h.getStyleClass().add("gb-option");
        return h;
    }

    public static HBox row(Node... n) {
        HBox h = new HBox(8, n);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    public static <T extends Region> T wide(T n) {
        n.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(n, Priority.ALWAYS);
        return n;
    }

    public static Region grow() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    public static Label muted(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("gb-muted");
        l.setWrapText(true);
        return l;
    }

    public static <T extends ButtonBase> T withIcon(T b, String icon) {
        b.setGraphic(Icons.of(icon, 16));
        b.setGraphicTextGap(8);
        return b;
    }

    public static <T extends ButtonBase> T quiet(T b) {
        b.getStyleClass().add("gb-quiet");
        return b;
    }

    public static Label chip(String text) {
        Label l = new Label(text);
        l.getStyleClass().setAll("label", "gb-chip");
        return l;
    }
}
