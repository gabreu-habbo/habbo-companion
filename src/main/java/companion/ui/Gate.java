package companion.ui;

import companion.engine.Engine;
import gbuild.ui.Icons;
import gbuild.ui.Motion;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

import java.net.URL;

/**
 * The connection screen: it covers the app until the player is inside the hotel. Nothing to click: it follows the
 * connection by itself (prepare → the game opens → the login) and, once in, plays the entrance with the logo and
 * the app's name, then lets the app show.
 */
public final class Gate extends StackPane {

    private static final String[] STEPS = {"Preparar a conexão", "Abrir o Habbo", "Entrar no hotel"};

    private final HBox[] rows = new HBox[STEPS.length];
    private final StackPane[] marks = new StackPane[STEPS.length];
    private final VBox card = new VBox();
    private final Label status = new Label();
    private final Label tagline = new Label("Conectando ao jogo");
    private final StackPane logo;
    private final Circle halo = new Circle(46);
    private int step = 0;
    private boolean failed;
    private boolean welcomed;
    private Timeline pulse;
    private Animation entrance;

    public Gate(URL logoImage) {
        getStyleClass().add("gb-gate");
        Node art = logoImage == null ? new Region() : image(logoImage);
        halo.getStyleClass().add("gb-gate-halo");
        halo.setOpacity(0);
        logo = new StackPane(halo, art);
        logo.setMinSize(96, 96);
        logo.setMaxSize(96, 96);
        Label name = new Label("Habbo Companion");
        name.getStyleClass().add("gb-gate-name");
        tagline.getStyleClass().add("gb-gate-tagline");
        for (int i = 0; i < STEPS.length; i++) {
            marks[i] = new StackPane();
            marks[i].getStyleClass().add("gb-gate-mark");
            marks[i].setMinSize(22, 22);
            marks[i].setMaxSize(22, 22);
            Label l = new Label(STEPS[i]);
            l.getStyleClass().add("gb-gate-step");
            rows[i] = new HBox(12, marks[i], l);
            rows[i].setAlignment(Pos.CENTER_LEFT);
            rows[i].getStyleClass().add("gb-gate-row");
            card.getChildren().add(rows[i]);
        }
        card.getStyleClass().add("gb-gate-card");
        card.setMaxWidth(280);
        status.getStyleClass().add("gb-gate-status");
        status.setWrapText(true);
        status.setMaxWidth(290);
        status.setAlignment(Pos.CENTER);
        status.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        VBox column = new VBox(logo, gap(16), name, gap(2), tagline, gap(26), card, gap(14), status);
        column.setAlignment(Pos.CENTER);
        column.setFillWidth(false);
        getChildren().add(column);
        status(Engine.Status.STARTING);
    }

    private static Node image(URL u) {
        ImageView v = new ImageView(new Image(u.toExternalForm(), 76, 76, true, true));
        v.setSmooth(true);
        return v;
    }

    private static Region gap(double h) {
        Region r = new Region();
        r.setMinHeight(h);
        r.setPrefHeight(h);
        return r;
    }

    /** 0: preparing, 1: waiting for the game, 2: waiting for the login. */
    public int step() { return step; }

    public boolean failed() { return failed; }

    /** Follows the connection. */
    public void status(Engine.Status s) {
        switch (s) {
            case STARTING -> show(0, false, "Preparando a conexão…");
            case WAITING -> show(1, false, "Abra o Habbo. Se ele já estiver aberto, recarregue o jogo.");
            case JOINING -> show(2, false, "Entrando no hotel…");
            case CONNECTED -> show(2, false, "Quase lá: carregando o seu personagem…");
            case NO_PERMISSION -> show(0, true, "Não consegui preparar a conexão: o app precisa poder editar o arquivo hosts do Windows.");
            case STOPPED -> { }
        }
    }

    /** The connection fell after the login: back to waiting for the game. */
    public void lost() {
        if (!welcomed) return;
        welcomed = false;
        if (entrance != null) entrance.stop();
        setVisible(true);
        setMouseTransparent(false);
        setOpacity(1);
        setScaleX(1);
        setScaleY(1);
        card.setOpacity(1);
        status.setOpacity(1);
        logo.setScaleX(1);
        logo.setScaleY(1);
        halo.setOpacity(0);
        tagline.setOpacity(1);
        tagline.setTranslateY(0);
        tagline.setText("Conectando ao jogo");
        show(1, false, "A conexão caiu. Esperando o Habbo voltar…");
    }

    private void show(int at, boolean error, String text) {
        if (welcomed) return;
        step = at;
        failed = error;
        status.setText(text);
        status.getStyleClass().remove("gb-gate-status-error");
        if (error) status.getStyleClass().add("gb-gate-status-error");
        for (int i = 0; i < marks.length; i++) {
            String state = i < at ? "done" : i == at ? (error ? "error" : "now") : "next";
            mark(i, state);
        }
        breathe(error ? null : marks[at]);
    }

    private void mark(int i, String state) {
        StackPane m = marks[i];
        if (state.equals(m.getProperties().get("state"))) return;
        boolean becameDone = "done".equals(state) && m.getProperties().get("state") != null;
        m.getProperties().put("state", state);
        m.getStyleClass().setAll("gb-gate-mark", "gb-gate-" + state);
        rows[i].getStyleClass().setAll("gb-gate-row", "gb-gate-row-" + state);
        m.getChildren().setAll(switch (state) {
            case "done" -> Icons.of("check", 12);
            case "error" -> text("!");
            default -> text(String.valueOf(i + 1));
        });
        if (becameDone) Motion.popIn(m);
    }

    private static Label text(String s) {
        Label l = new Label(s);
        l.getStyleClass().add("gb-gate-num");
        return l;
    }

    /** The step being waited on breathes softly, so the screen is clearly alive. */
    private void breathe(Node mark) {
        if (pulse != null) { pulse.stop(); pulse = null; }
        for (StackPane m : marks) m.setOpacity(1);
        if (mark == null || !Motion.on()) return;
        pulse = new Timeline(new KeyFrame(Duration.millis(0), new KeyValue(mark.opacityProperty(), 1)),
                new KeyFrame(Duration.millis(700), new KeyValue(mark.opacityProperty(), 0.45, Motion.EASE)),
                new KeyFrame(Duration.millis(1400), new KeyValue(mark.opacityProperty(), 1, Motion.EASE)));
        pulse.setCycleCount(Animation.INDEFINITE);
        pulse.play();
    }

    /**
     * The player is in the hotel: the last step checks, the logo springs up with a glow, the greeting comes in and
     * the screen opens onto the app; {@code then} runs as it opens (the app's own entrance).
     */
    public void welcome(String player, Runnable then) {
        if (welcomed || !isVisible()) return;
        welcomed = true;
        if (pulse != null) { pulse.stop(); pulse = null; }
        for (int i = 0; i < marks.length; i++) mark(i, "done");
        failed = false;
        status.getStyleClass().remove("gb-gate-status-error");
        if (!Motion.on()) { leave(); then.run(); return; }

        tagline.setText(player == null || player.isBlank() ? "Bem-vindo!" : "Bem-vindo, " + player + "!");
        tagline.setOpacity(0);
        tagline.setTranslateY(6);
        halo.setScaleX(0.6);
        halo.setScaleY(0.6);
        Timeline t = new Timeline(
                // the last check settles, then the steps step aside
                new KeyFrame(Duration.millis(260), new KeyValue(card.opacityProperty(), 1), new KeyValue(status.opacityProperty(), 1),
                        new KeyValue(logo.scaleXProperty(), 1), new KeyValue(logo.scaleYProperty(), 1),
                        new KeyValue(halo.opacityProperty(), 0)),
                new KeyFrame(Duration.millis(480), new KeyValue(card.opacityProperty(), 0, Motion.EASE),
                        new KeyValue(status.opacityProperty(), 0, Motion.EASE)),
                // the logo springs up and a glow spreads from it; the greeting rises in
                new KeyFrame(Duration.millis(320), new KeyValue(halo.opacityProperty(), 0.55)),
                new KeyFrame(Duration.millis(700), new KeyValue(logo.scaleXProperty(), 1.14, Motion.SPRING),
                        new KeyValue(logo.scaleYProperty(), 1.14, Motion.SPRING),
                        new KeyValue(tagline.opacityProperty(), 0), new KeyValue(tagline.translateYProperty(), 6)),
                new KeyFrame(Duration.millis(900), new KeyValue(halo.opacityProperty(), 0, Motion.EASE),
                        new KeyValue(halo.scaleXProperty(), 1.9, Motion.EASE), new KeyValue(halo.scaleYProperty(), 1.9, Motion.EASE),
                        new KeyValue(tagline.opacityProperty(), 1, Motion.EASE), new KeyValue(tagline.translateYProperty(), 0, Motion.EASE)),
                // a short hold, then it opens onto the app
                new KeyFrame(Duration.millis(1450), new KeyValue(opacityProperty(), 1), new KeyValue(scaleXProperty(), 1),
                        new KeyValue(scaleYProperty(), 1)),
                new KeyFrame(Duration.millis(1450), e -> then.run()),
                new KeyFrame(Duration.millis(1750), new KeyValue(opacityProperty(), 0, Motion.EASE),
                        new KeyValue(scaleXProperty(), 1.04, Motion.EASE), new KeyValue(scaleYProperty(), 1.04, Motion.EASE)));
        t.setOnFinished(e -> leave());
        entrance = t;
        setMouseTransparent(true);
        t.play();
    }

    private void leave() {
        setVisible(false);
        setMouseTransparent(true);
        setOpacity(1);
        setScaleX(1);
        setScaleY(1);
    }
}
