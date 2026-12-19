package gbuild.character;

import gbuild.ui.Icons;
import gbuild.ui.Switch;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

import static gbuild.ui.Blocks.*;

/** Personagem › Extras: one switch per comfort, grouped. */
public final class ExtrasView {

    private ExtrasView() { }

    public static Node[] build(Extras x, Consumer<String> say) {
        Switch afk = new Switch(x.antiAfkOn());
        Button minutes = new Button(x.minutes() + " min");
        minutes.setGraphic(Icons.of("chev", 12));
        minutes.setContentDisplay(ContentDisplay.RIGHT);
        minutes.getStyleClass().add("gb-value-chip");
        minutes.setTooltip(new Tooltip("De quanto em quanto tempo, se você não fizer nada"));
        HBox afkControls = new HBox(8, minutes, afk);
        afkControls.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        HBox afkRow = option("clock", "Não ficar ausente", "Um gesto invisível a cada " + x.minutes() + " min parado", afkControls);
        minutes.setOnAction(e -> {
            x.nextInterval();
            minutes.setText(x.minutes() + " min");
            ((javafx.scene.control.Label) ((VBox) afkRow.getChildren().get(1)).getChildren().get(1))
                    .setText("Um gesto invisível a cada " + x.minutes() + " min parado");
        });
        afk.setOnAction(e -> {
            x.setAntiAfk(afk.isSelected(), System.currentTimeMillis());
            say.accept(afk.isSelected() ? "Não ficar ausente: ligado. Desliga ao trocar de quarto." : "Não ficar ausente: desligado.");
        });
        return new Node[]{
                group("Presença", afkRow,
                        toggle(x, Extras.Option.KEEP_DANCE, "music", "Manter a dança ao trocar de quarto", null, say)),
                group("Avisos",
                        toggle(x, Extras.Option.ALERT_ENTRY, "bell", "Avisar quando alguém entrar", null, say)),
                group("Conversa",
                        toggle(x, Extras.Option.HIDE_BUBBLES, "bubble", "Esconder balões de fala", "Os dos outros; os seus continuam", say),
                        toggle(x, Extras.Option.NO_TYPING, "typing", "Não mostrar \"digitando…\"", null, say)),
                group("No quarto",
                        toggle(x, Extras.Option.NO_TURN, "user", "Não virar ao clicar em alguém", null, say),
                        toggle(x, Extras.Option.CLICK_THROUGH, "pointer", "Clicar através das pessoas", "Só no seu jogo", say))};
    }

    private static Node group(String title, Node... rows) {
        VBox v = new VBox(4, head(title, null));
        v.getChildren().addAll(rows);
        return v;
    }

    private static Node toggle(Extras x, Extras.Option o, String icon, String name, String sub, Consumer<String> say) {
        Switch s = new Switch(x.on(o));
        s.setOnAction(e -> {
            x.set(o, s.isSelected());
            say.accept(name + ": " + (s.isSelected() ? "ligado." : "desligado."));
        });
        return option(icon, name, sub, s);
    }
}
