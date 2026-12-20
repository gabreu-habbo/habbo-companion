package gbuild.ui;

import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;

import java.util.function.IntConsumer;

/** Up / down for the ghost's height; the field in between is the step (0,01 to 10,00 tiles, typed with , or .). */
public class HeightPad extends VBox {

    private final TextField step = new TextField("0,10");

    public HeightPad(IntConsumer onHeight) {
        setSpacing(4);
        setAlignment(Pos.CENTER);
        step.getStyleClass().add("gb-step-field");
        step.setAlignment(Pos.CENTER);
        step.setStyle("-fx-padding: 0 2 0 2; -fx-font-size: 14px;");
        step.setPrefColumnCount(4);
        step.setTooltip(new Tooltip("Passo da altura (0,01 a 10)"));
        step.focusedProperty().addListener((o, was, now) -> {
            if (!now) step.setText(String.format(java.util.Locale.ROOT, "%d,%02d", hundredths() / 100, hundredths() % 100));
        });
        up = key("plus", "Subir", () -> onHeight.accept(hundredths()));
        down = key("minus", "Descer", () -> onHeight.accept(-hundredths()));
        getChildren().addAll(up, step, down);
    }

    private Button up, down;

    /** Lights + or −: a keyboard shortcut shows which key it stood for. */
    public void flash(boolean rise) { Motion.flash(rise ? up : down); }

    /** The step in hundredths, at least 1. */
    public int hundredths() { return parseHundredths(step.getText(), 0.10); }

    /** What the user typed ("0,05" or "0.05"), else the fallback; at least 1 hundredth, at most 10.00. */
    public static int parseHundredths(String typed, Double fallback) {
        double v;
        try { v = Double.parseDouble(typed.trim().replace(',', '.')); }
        catch (RuntimeException e) { v = fallback == null ? 0.10 : fallback; }
        return Math.max(1, Math.min(1000, (int) Math.round(v * 100)));
    }

    private static Button key(String icon, String tip, Runnable r) {
        Button b = new Button();
        b.setGraphic(Icons.of(icon, 18));
        b.getStyleClass().add("gb-key");
        b.setTooltip(new Tooltip(tip));
        b.setOnAction(e -> r.run());
        return b;
    }
}
