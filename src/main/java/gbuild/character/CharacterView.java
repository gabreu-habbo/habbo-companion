package gbuild.character;

import gbuild.profile.Profile;
import gbuild.ui.Icons;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static gbuild.ui.Blocks.*;

/**
 * The Personagem screens. Visual: the avatar big (or the look being tried on), saved looks, look codes. Ações: dances,
 * gestures, signs, motto. No quarto: the people here and their looks. Wearing what is tried on is the bar's main button
 * ({@link #trying()}, {@link #wearShown()}, {@link #backToMine()}).
 */
public final class CharacterView {

    private static final String PREVIOUS = "Meu look anterior";

    private final People people;
    private final LookBook book;
    private final CharacterActions act;
    private final Supplier<String> host;
    private final Consumer<String> say;
    private final AvatarImages images = new AvatarImages();
    private Runnable onChange = () -> { };

    // the avatar
    private final ImageView body = new ImageView();
    private final Label mottoTop = new Label(), trying = new Label();
    private Look shown;          // what the avatar shows
    private String shownTitle;   // null: my own look
    private int dir = 2;

    // visual
    private final TextField saveName = new TextField();
    private final HBox saveRow;
    private final TextField code = new TextField();
    private final VBox lookList = new VBox();
    private final Label lookCount = new Label("0");

    // actions
    private final TextField mottoField = new TextField();
    private final Label mottoCount = new Label();

    // room
    private final VBox peopleList = new VBox();
    private final Label peopleCount = new Label("0");
    private String peopleShown = "";

    public CharacterView(People people, LookBook book, CharacterActions act, Supplier<String> host, Consumer<String> say) {
        this.people = people;
        this.book = book;
        this.act = act;
        this.host = host;
        this.say = say;
        body.setPreserveRatio(true);
        body.setSmooth(false);
        body.setFitHeight(168);
        mottoTop.getStyleClass().add("gb-muted");
        mottoTop.setMaxWidth(220);
        trying.getStyleClass().add("gb-trying");
        lookCount.getStyleClass().add("gb-muted");
        peopleCount.getStyleClass().add("gb-muted");
        mottoCount.getStyleClass().add("gb-muted");
        saveName.setPromptText("Nome do look");
        Button ok = iconOnly("check", "Salvar com este nome");
        ok.setOnAction(e -> saveShown());
        saveName.setOnAction(e -> saveShown());
        saveRow = row(wide(saveName), ok);
        saveRow.setVisible(false);
        saveRow.setManaged(false);
        code.setPromptText("Colar código de look");
        mottoField.setPromptText("Sua missão");
        mottoField.setTextFormatter(new TextFormatter<String>(c ->
                c.getControlNewText().length() <= CharacterActions.MOTTO_MAX ? c : null));
        mottoField.textProperty().addListener((o, a, b) -> mottoCount.setText(b.length() + " / " + CharacterActions.MOTTO_MAX));
    }

    /** Called when what the bar shows changes (trying a look on or not). */
    public void setOnChange(Runnable r) { onChange = r == null ? () -> { } : r; }

    // ------------------------------------------------------------------ the bar

    /** A look is being tried on (the bar offers Vestir and Voltar ao meu). */
    public boolean trying() { return shownTitle != null; }

    /** What the bar's main button says while trying on. */
    public String wearLabel() {
        if (shownTitle == null) return "";
        return shownTitle.startsWith("look de ") ? "Vestir o " + shownTitle : "Vestir " + shownTitle;
    }

    public void wearShown() { wear(shown, shownTitle); }

    public void backToMine() {
        act.stopTryingOn();
        shown = null;
        shownTitle = null;
        refresh();
        onChange.run();
    }

    // ------------------------------------------------------------------ the avatar on top

    private Node cover() {
        Button left = quiet(iconOnly("ccw", "Girar"));
        Button right = quiet(iconOnly("cw", "Girar"));
        left.setOnAction(e -> turn(1));
        right.setOnAction(e -> turn(-1));
        Node placeholder = Icons.of("user", 48);
        placeholder.visibleProperty().bind(body.imageProperty().isNull());
        StackPane stage = new StackPane(placeholder, body, mottoTop, new HBox(4, left, right), trying);
        stage.getStyleClass().add("gb-cover");
        stage.setMinHeight(216);
        stage.setPrefHeight(216);
        StackPane.setAlignment(body, Pos.BOTTOM_CENTER);
        StackPane.setMargin(body, new javafx.geometry.Insets(0, 0, 16, 0));
        StackPane.setAlignment(mottoTop, Pos.TOP_LEFT);
        StackPane.setMargin(mottoTop, new javafx.geometry.Insets(12, 0, 0, 12));
        HBox turns = (HBox) stage.getChildren().get(3);
        turns.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        StackPane.setAlignment(turns, Pos.TOP_RIGHT);
        StackPane.setMargin(turns, new javafx.geometry.Insets(8, 8, 0, 0));
        StackPane.setAlignment(trying, Pos.BOTTOM_LEFT);
        StackPane.setMargin(trying, new javafx.geometry.Insets(0, 0, 12, 12));
        return stage;
    }

    private void turn(int by) {
        dir = Math.floorMod(dir + by, 8);
        drawBody();
    }

    private void drawBody() {
        if (shown == null || !Look.validFigure(shown.figure())) { body.setImage(null); return; }
        Look want = shown;
        int d = dir;
        images.load(Profile.bodyUrl(want.figure(), host.get(), d), img -> {
            if (want.equals(shown) && d == dir) body.setImage(img);
        });
    }

    /** Shows a look on the avatar (and on my avatar in the game, only for me when I am in a room). */
    private void tryOn(Look l, String title) {
        shown = l;
        shownTitle = title;
        CharacterActions.Result r = act.tryOn(l);
        say.accept(r == CharacterActions.Result.SENT
                ? "Provando \"" + title + "\": só você vê. Vestir deixa para valer."
                : "Provando \"" + title + "\" aqui. Num quarto você também se vê com ele no jogo.");
        refresh();
        onChange.run();
    }

    /** Wears a look for real. The look I had is kept first as "Meu look anterior", so nothing is lost. */
    private void wear(Look l, String title) {
        if (l == null) return;
        Look mine = people.myLook();
        if (people.known() && !mine.figure().equals(l.figure())) book.save(PREVIOUS, mine.gender(), mine.figure());
        report(act.wear(l), "Vestindo \"" + title + "\".");
        if (shownTitle != null) { shown = null; shownTitle = null; }
        refresh();
        onChange.run();
    }

    private void saveShown() {
        Look l = shown != null ? shown : people.myLook();
        if (!Look.validFigure(l.figure())) { say.accept("Ainda não sei o seu look: entre no Habbo."); return; }
        Look s = book.save(saveName.getText(), l.gender(), l.figure());
        saveName.clear();
        saveRow.setVisible(false);
        saveRow.setManaged(false);
        say.accept("Look \"" + s.name() + "\" salvo.");
        refresh();
    }

    // ------------------------------------------------------------------ screens

    public Node[] visual() {
        Button saveNow = quiet(withIcon(new Button("Salvar o atual"), "plus"));
        saveNow.setOnAction(e -> {
            boolean open = !saveRow.isVisible();
            saveRow.setVisible(open);
            saveRow.setManaged(open);
            if (open) saveName.requestFocus();
        });
        Button copy = iconOnly("copy", "Copiar o código do look mostrado, para mandar a um amigo");
        copy.setOnAction(e -> {
            Look l = shown != null ? shown : people.myLook();
            if (!Look.validFigure(l.figure())) return;
            ClipboardContent c = new ClipboardContent();
            c.putString(l.gender() + ":" + l.figure());
            Clipboard.getSystemClipboard().setContent(c);
            say.accept("Código do look copiado.");
        });
        Button use = withIcon(new Button("Provar"), "eye");
        use.setOnAction(e -> {
            Look l = parseCode(code.getText());
            if (l == null) { say.accept("Esse código não é um look do Habbo."); return; }
            code.clear();
            tryOn(l, "código colado");
        });
        code.setOnAction(e -> use.fire());
        return new Node[]{cover(),
                section("Looks salvos", lookCount, saveNow, saveRow, list(lookList)),
                row(wide(code), use, copy)};
    }

    public Node[] actions() {
        Button stopDance = iconOnly("stop", "Parar de dançar");
        stopDance.setOnAction(e -> report(act.dance(0), "Parou de dançar."));
        GridPane dances = grid(new Node[]{
                action("Normal", () -> act.dance(1), "Dançando."),
                action("Pogo", () -> act.dance(2), "Dançando."),
                action("Duck", () -> act.dance(3), "Dançando."),
                action("Rollie", () -> act.dance(4), "Dançando."), stopDance}, 5, 8, true);
        GridPane gestures = grid(new Node[]{
                tile("Acenar", "hand", () -> act.expression(1)),
                tile("Beijo", "heart", () -> act.expression(2)),
                tile("Rir", "laugh", () -> act.expression(3)),
                tile("Joinha", "thumb", () -> act.expression(7)),
                tile("Dormir", "moon", () -> act.expression(5)),
                tile("Sentar", "chair", () -> act.sit(true)),
                tile("Levantar", "up", () -> act.sit(false))}, 4, 8, false);
        Node[] signButtons = new Node[18];
        String[] icons = {"heart", "skull", "excl", "ball", "smile"};
        String[] tips = {"Coração", "Caveira", "Exclamação", "Bola", "Sorriso", "Cartão vermelho", "Cartão amarelo"};
        for (int i = 0; i < 18; i++) {
            int n = i;
            Button b = new Button(i <= 10 ? String.valueOf(i) : "");
            if (i > 10 && i < 16) b.setGraphic(Icons.of(icons[i - 11], 16));
            if (i >= 16) {
                Rectangle card = new Rectangle(12, 16, Color.web(i == 16 ? "#e5484d" : "#f5c518"));
                card.setArcWidth(4);
                card.setArcHeight(4);
                b.setGraphic(card);
            }
            if (i > 10) b.setTooltip(new Tooltip(tips[i - 11]));
            b.setStyle("-fx-padding: 0;");
            b.setTextOverrun(javafx.scene.control.OverrunStyle.CLIP);
            b.setOnAction(e -> report(act.sign(n), null));
            signButtons[i] = b;
        }
        Button saveMotto = iconOnly("check", "Salvar a missão");
        saveMotto.setOnAction(e -> report(act.motto(mottoField.getText()), "Missão trocada."));
        mottoField.setOnAction(e -> saveMotto.fire());
        if (mottoField.getText().isEmpty()) mottoField.setText(people.myMotto());
        mottoCount.setText(mottoField.getText().length() + " / " + CharacterActions.MOTTO_MAX);
        Label hc = new Label("HC: Pogo, Duck, Rollie");
        hc.getStyleClass().add("gb-muted");
        return new Node[]{
                section("Dança", hc, null, dances),
                section("Gestos", null, null, gestures),
                section("Placas", null, null, grid(signButtons, 9, 4, true)),
                section("Missão", mottoCount, null, row(wide(mottoField), saveMotto))};
    }

    public Node[] room() {
        return new Node[]{section("Pessoas no quarto", peopleCount, null, list(peopleList))};
    }

    // ------------------------------------------------------------------ refresh

    /** Call on the FX thread whenever people or looks change. */
    public void refresh() {
        boolean mine = shownTitle == null;
        Look l = mine ? people.myLook() : shown;
        if (mine) shown = Look.validFigure(l.figure()) ? l : null;
        String m = mine ? people.myMotto() : "";
        mottoTop.setText(m == null ? "" : m);
        mottoTop.setGraphic(m == null || m.isEmpty() ? null : Icons.of("chat", 14));
        trying.setText(mine ? "" : "Provando: " + shownTitle);
        trying.setGraphic(mine ? null : Icons.of("eye", 14));
        trying.setVisible(!mine);
        drawBody();

        List<Look> looks = book.all();
        lookCount.setText(String.valueOf(looks.size()));
        lookList.getChildren().clear();
        if (looks.isEmpty()) lookList.getChildren().add(emptyRow("Nenhum look salvo ainda. Salve o seu acima."));
        for (Look x : looks) lookList.getChildren().add(lookRow(x, lookList.getChildren().isEmpty()));
        List<People.Person> others = people.others();
        String sig = others + "|" + shownTitle;
        if (!sig.equals(peopleShown)) {
            peopleShown = sig;
            peopleCount.setText(String.valueOf(others.size()));
            peopleList.getChildren().clear();
            if (others.isEmpty()) peopleList.getChildren().add(emptyRow("Ninguém mais aqui. Entre num quarto com outras pessoas."));
            for (People.Person p : others) peopleList.getChildren().add(personRow(p, peopleList.getChildren().isEmpty()));
        }
    }

    private Node lookRow(Look l, boolean first) {
        Button tryBtn = quiet(iconOnly("eye", "Provar"));
        tryBtn.setOnAction(e -> tryOn(l, l.name()));
        Button del = quiet(iconOnly("trash", "Apagar este look"));
        del.setOnAction(e -> { book.remove(l.name()); say.accept("Look \"" + l.name() + "\" apagado."); refresh(); });
        Label n = new Label(l.name());
        n.setStyle("-fx-font-weight: 600;");
        HBox r = item(first, head(l.figure()), wide(n), tryBtn, del);
        if (l.name().equals(shownTitle)) r.setStyle("-fx-background-color: #ffd23f1a;");
        return r;
    }

    private Node personRow(People.Person p, boolean first) {
        Look theirs = new Look(p.name(), p.gender(), p.figure());
        Label n = new Label(p.name());
        n.setStyle("-fx-font-weight: 600;");
        Label m = new Label(p.motto() == null || p.motto().isEmpty() ? "sem missão" : p.motto());
        m.getStyleClass().add("gb-muted");
        VBox who = new VBox(1, n, m);
        Button tryBtn = quiet(iconOnly("eye", "Provar o look de " + p.name()));
        tryBtn.setOnAction(e -> tryOn(theirs, "look de " + p.name()));
        Button save = quiet(iconOnly("save", "Salvar o look de " + p.name()));
        save.setOnAction(e -> {
            if (!Look.validFigure(p.figure())) return;
            book.save("Look de " + p.name(), p.gender(), p.figure());
            say.accept("Look de " + p.name() + " salvo.");
            refresh();
        });
        HBox r = item(first, head(p.figure()), wide(who), tryBtn, save);
        r.setMinHeight(56);
        if (("look de " + p.name()).equals(shownTitle)) r.setStyle("-fx-background-color: #ffd23f1a;");
        return r;
    }

    // ------------------------------------------------------------------ small pieces

    /** A section: title (count beside it, an action at the end), then its body. */
    private static VBox section(String title, Node count, Node action, Node... body) {
        HBox h = gbuild.ui.Blocks.head(title, action);
        h.setSpacing(8);
        if (count != null) h.getChildren().add(1, count);
        VBox v = new VBox(8, h);
        for (Node b : body) if (b != null) v.getChildren().add(b);
        return v;
    }

    private static HBox item(boolean first, Node... n) {
        HBox h = new HBox(12, n);
        h.setAlignment(Pos.CENTER_LEFT);
        h.getStyleClass().add("gb-row-item");
        if (first) h.getStyleClass().add("first");
        return h;
    }

    private static Node emptyRow(String text) {
        HBox h = item(true, muted(text));
        h.setStyle("-fx-padding: 12;");
        return h;
    }

    private Node head(String figure) {
        ImageView v = new ImageView();
        v.setFitWidth(28);
        v.setFitHeight(28);
        v.setPreserveRatio(true);
        v.setSmooth(false);
        StackPane s = new StackPane(v);
        s.setMinSize(30, 30);
        s.setPrefSize(30, 30);
        if (Look.validFigure(figure)) images.load(Profile.headUrl(figure, host.get()), v::setImage);
        return s;
    }

    private Button action(String text, Supplier<CharacterActions.Result> run, String done) {
        Button b = new Button(text);
        b.setOnAction(e -> report(run.get(), done));
        return b;
    }

    private Button tile(String text, String icon, Supplier<CharacterActions.Result> run) {
        Button b = new Button(text);
        b.setGraphic(Icons.of(icon, 18));
        b.getStyleClass().add("gb-tile");
        b.setOnAction(e -> report(run.get(), null));
        return b;
    }

    /** Equal columns; the last column is a square key when {@code lastSquare} and the row has a stop key. */
    private static GridPane grid(Node[] n, int cols, double gap, boolean fill) {
        GridPane g = new GridPane();
        g.setHgap(gap);
        g.setVgap(gap);
        boolean danceRow = cols == 5 && n.length == 5;
        for (int c = 0; c < cols; c++) {
            ColumnConstraints cc = new ColumnConstraints();
            if (danceRow && c == 4) { cc.setMinWidth(36); cc.setPrefWidth(36); cc.setMaxWidth(36); }
            else { cc.setHgrow(Priority.ALWAYS); cc.setFillWidth(true); cc.setMinWidth(0); }
            g.getColumnConstraints().add(cc);
        }
        for (int i = 0; i < n.length; i++) {
            if (n[i] instanceof Region r) { r.setMaxWidth(Double.MAX_VALUE); r.setMinWidth(0); }
            g.add(n[i], i % cols, i / cols);
        }
        return g;
    }

    private static Button iconOnly(String icon, String tip) {
        Button b = new Button();
        b.setGraphic(Icons.of(icon, 16));
        b.getStyleClass().add("gb-icon-btn");
        b.setTooltip(new Tooltip(tip));
        return b;
    }

    private static Node list(VBox content) {
        ScrollPane s = new ScrollPane(content);
        s.setFitToWidth(true);
        s.setMaxHeight(240);
        s.getStyleClass().add("gb-list");
        content.getChildren().addListener((javafx.collections.ListChangeListener<Node>) c ->
                s.setPrefViewportHeight(Math.min(240, Math.max(48, content.getChildren().size() * 49))));
        StackPane box = new StackPane(s);
        box.getStyleClass().add("gb-rows");
        return box;
    }

    private void report(CharacterActions.Result r, String done) {
        switch (r) {
            case SENT -> { if (done != null) say.accept(done); }
            case TOO_FAST -> say.accept("Uma ação por segundo: espere um instante.");
            case NOT_IN_ROOM -> say.accept("Entre num quarto primeiro.");
            case INVALID -> say.accept("Isso o jogo não aceita.");
            case FAILED -> say.accept("O jogo não aceitou agora. Tente de novo.");
        }
    }

    /** "F:hr-1-2.hd-..." or just the figure (then my gender). */
    Look parseCode(String text) {
        if (text == null) return null;
        String t = text.trim();
        String g = people.myLook().gender();
        if (t.length() > 2 && t.charAt(1) == ':') { g = Look.gender(t.substring(0, 1)); t = t.substring(2); }
        return Look.validFigure(t) ? new Look("", g, t) : null;
    }
}
