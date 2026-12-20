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
    private final Circle halo = new Circle(46), halo2 = new Circle(46);
    private final Label name = new Label("Habbo Companion");
    private final Region line = new Region();
    private final VBox brand;
    private int step = 0;
    private boolean failed;
    private boolean welcomed;
    private Animation entrance;

    public Gate(URL logoImage) {
        getStyleClass().add("gb-gate");
        Node art = logoImage == null ? new Region() : image(logoImage);
        halo.getStyleClass().add("gb-gate-halo");
        halo.setOpacity(0);
        halo2.getStyleClass().add("gb-gate-halo");
        halo2.setOpacity(0);
        logo = new StackPane(halo2, halo, art);
        logo.setMinSize(96, 96);
        logo.setMaxSize(96, 96);
        name.getStyleClass().add("gb-gate-name");
        line.getStyleClass().add("gb-gate-line");
        line.setMinSize(0, 2);
        line.setPrefSize(0, 2);
        line.setMaxSize(Region.USE_PREF_SIZE, 2);
        line.setOpacity(0);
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
        brand = new VBox(logo, gap(16), name, gap(6), line, gap(6), tagline);
        brand.setAlignment(Pos.CENTER);
        brand.setFillWidth(false);
        VBox column = new VBox(brand, gap(22), card, gap(14), status);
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
        logo.setRotate(0);
        brand.setTranslateY(0);
        halo.setOpacity(0);
        halo2.setOpacity(0);
        line.setOpacity(0);
        line.setPrefWidth(0);
        tagline.setOpacity(1);
        tagline.setTranslateY(0);
        for (HBox row : rows) { row.setOpacity(1); row.setTranslateX(0); }
        tagline.setText("Conectando ao jogo");
        show(1, false, "O Habbo saiu. Abra o jogo de novo para continuar.");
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

    /**
     * The player is in the hotel: the last step checks, the logo springs up with a glow, the greeting comes in and
     * the screen opens onto the app; {@code then} runs as it opens (the app's own entrance).
     */
    public void welcome(String player, Runnable then) {
        if (welcomed || !isVisible()) return;
        welcomed = true;
        for (int i = 0; i < marks.length; i++) mark(i, "done");
        failed = false;
        status.getStyleClass().remove("gb-gate-status-error");
        if (!Motion.on()) { leave(); then.run(); return; }

        tagline.setText(player == null || player.isBlank() ? "Bem-vindo!" : "Bem-vindo, " + player + "!");
        tagline.setOpacity(0);
        tagline.setTranslateY(10);
        // the steps leave, so the logo and the name glide down to the middle of the window
        double middle = (card.getHeight() + 22 + 14 + status.getHeight()) / 2;
        for (Circle c : new Circle[]{halo, halo2}) { c.setScaleX(0.6); c.setScaleY(0.6); c.setOpacity(0); }
        java.util.List<KeyFrame> k = new java.util.ArrayList<>();
        // 0–700 ms: the last check settles, then the steps slide away one by one and the hint fades
        for (int i = 0; i < rows.length; i++) {
            double at = 380 + i * 70;
            k.add(new KeyFrame(Duration.millis(at), new KeyValue(rows[i].opacityProperty(), 1), new KeyValue(rows[i].translateXProperty(), 0)));
            k.add(new KeyFrame(Duration.millis(at + 260), new KeyValue(rows[i].opacityProperty(), 0, Motion.EASE),
                    new KeyValue(rows[i].translateXProperty(), -14, Motion.EASE)));
        }
        k.add(new KeyFrame(Duration.millis(380), new KeyValue(status.opacityProperty(), 1), new KeyValue(card.opacityProperty(), 1),
                new KeyValue(brand.translateYProperty(), 0)));
        k.add(new KeyFrame(Duration.millis(640), new KeyValue(status.opacityProperty(), 0, Motion.EASE)));
        k.add(new KeyFrame(Duration.millis(900), new KeyValue(card.opacityProperty(), 0, Motion.EASE)));
        k.add(new KeyFrame(Duration.millis(1300), new KeyValue(brand.translateYProperty(), middle, Motion.EASE)));
        // 700–1500 ms: the logo grows with a small sway, and two rings of light spread from it
        k.add(new KeyFrame(Duration.millis(700), new KeyValue(logo.scaleXProperty(), 1), new KeyValue(logo.scaleYProperty(), 1),
                new KeyValue(logo.rotateProperty(), 0)));
        k.add(new KeyFrame(Duration.millis(900), new KeyValue(logo.rotateProperty(), -8, Motion.EASE)));
        k.add(new KeyFrame(Duration.millis(1150), new KeyValue(logo.rotateProperty(), 5, Motion.EASE)));
        k.add(new KeyFrame(Duration.millis(1400), new KeyValue(logo.rotateProperty(), 0, Motion.EASE)));
        k.add(new KeyFrame(Duration.millis(1250), new KeyValue(logo.scaleXProperty(), 1.2, Motion.SPRING),
                new KeyValue(logo.scaleYProperty(), 1.2, Motion.SPRING)));
        ring(k, halo, 800);
        ring(k, halo2, 1050);
        // 1200–1700 ms: a yellow line opens under the name and the greeting rises in
        k.add(new KeyFrame(Duration.millis(1200), new KeyValue(line.prefWidthProperty(), 0), new KeyValue(line.opacityProperty(), 0),
                new KeyValue(tagline.opacityProperty(), 0), new KeyValue(tagline.translateYProperty(), 10)));
        k.add(new KeyFrame(Duration.millis(1600), new KeyValue(line.prefWidthProperty(), 150, Motion.EASE),
                new KeyValue(line.opacityProperty(), 1, Motion.EASE)));
        k.add(new KeyFrame(Duration.millis(1750), new KeyValue(tagline.opacityProperty(), 1, Motion.EASE),
                new KeyValue(tagline.translateYProperty(), 0, Motion.EASE)));
        // a hold to read it, then everything opens onto the app
        k.add(new KeyFrame(Duration.millis(2250), new KeyValue(opacityProperty(), 1), new KeyValue(scaleXProperty(), 1),
                new KeyValue(scaleYProperty(), 1)));
        k.add(new KeyFrame(Duration.millis(2250), e -> then.run()));
        k.add(new KeyFrame(Duration.millis(2700), new KeyValue(opacityProperty(), 0, Motion.EASE),
                new KeyValue(scaleXProperty(), 1.05, Motion.EASE), new KeyValue(scaleYProperty(), 1.05, Motion.EASE)));
        Timeline t = new Timeline(k.toArray(KeyFrame[]::new));
        t.setOnFinished(e -> leave());
        entrance = t;
        setMouseTransparent(true);
        t.play();
    }

    /** A ring of light that spreads from the logo and fades, starting at {@code from} ms. */
    private static void ring(java.util.List<KeyFrame> k, Circle c, double from) {
        k.add(new KeyFrame(Duration.millis(from), new KeyValue(c.opacityProperty(), 0), new KeyValue(c.scaleXProperty(), 0.6),
                new KeyValue(c.scaleYProperty(), 0.6)));
        k.add(new KeyFrame(Duration.millis(from + 120), new KeyValue(c.opacityProperty(), 0.6)));
        k.add(new KeyFrame(Duration.millis(from + 900), new KeyValue(c.opacityProperty(), 0, Motion.EASE),
                new KeyValue(c.scaleXProperty(), 2.3, Motion.EASE), new KeyValue(c.scaleYProperty(), 2.3, Motion.EASE)));
    }

    /** The screen's own opening when the app starts: the logo springs in, then the name, then the steps. */
    public void intro() {
        if (!Motion.on() || welcomed) return;
        Node[] parts = {name, tagline, card, status};
        logo.setOpacity(0);
        logo.setScaleX(0.6);
        logo.setScaleY(0.6);
        for (Node n : parts) { n.setOpacity(0); n.setTranslateY(12); }
        java.util.List<KeyFrame> k = new java.util.ArrayList<>();
        k.add(new KeyFrame(Duration.millis(260), new KeyValue(logo.opacityProperty(), 1, Motion.EASE)));
        k.add(new KeyFrame(Duration.millis(620), new KeyValue(logo.scaleXProperty(), 1, Motion.SPRING),
                new KeyValue(logo.scaleYProperty(), 1, Motion.SPRING)));
        for (int i = 0; i < parts.length; i++) {
            double at = 220 + i * 110;
            k.add(new KeyFrame(Duration.millis(at), new KeyValue(parts[i].opacityProperty(), 0), new KeyValue(parts[i].translateYProperty(), 12)));
            k.add(new KeyFrame(Duration.millis(at + 380), new KeyValue(parts[i].opacityProperty(), 1, Motion.EASE),
                    new KeyValue(parts[i].translateYProperty(), 0, Motion.EASE)));
        }
        new Timeline(k.toArray(KeyFrame[]::new)).play();
    }

    private void leave() {
        setVisible(false);
        setMouseTransparent(true);
        setOpacity(1);
        setScaleX(1);
        setScaleY(1);
    }
}
