package gbuild.ui;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Notices: the latest one as a small pill just above the bottom bar (coloured by what it is: done, problem, click asked,
 * info), and the Registro with every line, opened by the board icon at the left of the bar. A red dot on that icon
 * tells a problem came while the Registro was closed; an error pill has "Ver" to open it.
 */
public final class NoticeBar {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final int KEEP = 400;
    /** Height the screens keep free at their bottom, so a pill covers nothing. */
    public static final double STRIP = 40;

    private final StackPane toastIcon = new StackPane();
    private final Label toastText = new Label();
    private final Hyperlink toastLink = new Hyperlink("Ver");
    private final HBox toast;
    private final VBox layer;
    private final ToggleButton button = new ToggleButton();
    private final Region dot = new Region();
    private final StackPane buttonWithDot;
    private final VBox entries = new VBox(2);
    private final ScrollPane scroll = new ScrollPane(entries);
    private final VBox register;
    private final Deque<String> plain = new ArrayDeque<>();
    private final PauseTransition hide = new PauseTransition();
    private Runnable onResize = () -> { };

    public NoticeBar(String first) {
        toastText.getStyleClass().add("gb-toast-text");
        toastText.setMaxWidth(280);
        toastIcon.getStyleClass().add("gb-toast-icon");
        toastLink.getStyleClass().add("gb-toast-link");
        toastLink.setOnAction(e -> openRegister(true));
        toast = new HBox(8, toastIcon, toastText, toastLink);
        toast.setAlignment(Pos.CENTER_LEFT);
        toast.getStyleClass().add("gb-toast");
        toast.setMaxWidth(Region.USE_PREF_SIZE);
        toast.setVisible(false);
        layer = new VBox(toast);
        layer.setAlignment(Pos.BOTTOM_CENTER);
        layer.setPickOnBounds(false);
        layer.setStyle("-fx-padding: 0 12 8 12;");
        hide.setOnFinished(e -> Motion.toastOut(toast, () -> toast.setVisible(false)));

        button.setGraphic(Icons.of("board", 18));
        button.getStyleClass().addAll("gb-icon-btn", "gb-reg-btn");
        button.setTooltip(new Tooltip("Registro"));
        dot.getStyleClass().add("gb-notice-dot");
        dot.setVisible(false);
        dot.setMouseTransparent(true);
        buttonWithDot = new StackPane(button, dot);
        StackPane.setAlignment(dot, Pos.TOP_RIGHT);
        buttonWithDot.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);

        Label title = new Label("REGISTRO");
        title.getStyleClass().add("gb-card-title");
        Button copy = small("Copiar", "clipboard");
        copy.setOnAction(e -> {
            ClipboardContent c = new ClipboardContent();
            c.putString(String.join("\n", plain));
            Clipboard.getSystemClipboard().setContent(c);
        });
        Button clear = small("Limpar", "trash");
        clear.setOnAction(e -> { entries.getChildren().clear(); plain.clear(); });
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox head = new HBox(4, title, space, copy, clear);
        head.setAlignment(Pos.CENTER_LEFT);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(160);
        scroll.getStyleClass().add("gb-list");
        entries.heightProperty().addListener((o, a, b) -> scroll.setVvalue(1));
        register = new VBox(6, head, scroll);
        register.getStyleClass().add("gb-register");
        register.setVisible(false);
        register.setManaged(false);
        button.setOnAction(e -> openRegister(button.isSelected()));

        if (first != null && !first.isBlank()) add(LocalTime.now().format(TIME), first);
    }

    /** The pill, to lay over the bottom of the screen (it lets clicks through around it). */
    public Node toasts() { return layer; }

    /** The board icon for the left of the bar. */
    public Node button() { return buttonWithDot; }

    /** The Registro panel, to sit right above the bar. */
    public Node panel() { return register; }

    public void setOnResize(Runnable r) { onResize = r; }

    /** A pill only (prompts and progress). Any thread. */
    public void say(String s) {
        String time = LocalTime.now().format(TIME);
        fx(() -> {
            if (Notice.cut(s)) add(time, s);        // the pill says it short; the rest goes to the Registro
            show(s);
        });
    }

    /** A pill and a line in the Registro. Any thread. */
    public void log(String s) {
        String time = LocalTime.now().format(TIME);
        fx(() -> {
            add(time, s);
            show(s.lines().findFirst().orElse(s));
        });
    }

    private void openRegister(boolean open) {
        button.setSelected(open);
        register.setVisible(open);
        register.setManaged(open);
        if (open) dot.setVisible(false);
        onResize.run();
    }

    private void show(String s) {
        if (s == null || s.isBlank()) { toast.setVisible(false); return; }
        Notice.Tone t = Notice.toneOf(s);
        String brief = Notice.brief(s);
        toastText.setText(brief.isEmpty() ? s.strip() : brief);
        toastText.setTooltip(brief.length() < s.strip().length() - 1 ? new Tooltip(s.strip()) : null);
        toastIcon.getChildren().setAll(Icons.of(switch (t) {
            case ERROR -> "x";
            case OK -> "check";
            case PROMPT -> "pointer";
            default -> "excl";
        }, 13));
        toast.getStyleClass().removeIf(c -> c.startsWith("gb-toast-"));
        toast.getStyleClass().add("gb-toast-" + t.name().toLowerCase());
        boolean err = t == Notice.Tone.ERROR;
        toastLink.setVisible(err);
        toastLink.setManaged(err);
        boolean fresh = !toast.isVisible();
        toast.setVisible(true);
        if (fresh) Motion.toastIn(toast); else Motion.bump(toast);
        if (err) Motion.shake(toast);                  // an error also shakes once, so it is not taken for news
        hide.stop();
        // a click asked stays until the next notice; the rest go away by themselves
        if (t != Notice.Tone.PROMPT) {
            hide.setDuration(Duration.seconds(switch (t) { case OK -> 3; case INFO -> 4; case WARN -> 6; default -> 9; }));
            hide.playFromStart();
        }
    }

    private void add(String time, String s) {
        Notice.Tone t = Notice.toneOf(s);
        Label when = new Label(time);
        when.getStyleClass().add("gb-reg-time");
        when.setMinWidth(Region.USE_PREF_SIZE);
        Region mark = new Region();
        mark.getStyleClass().addAll("gb-reg-mark", "gb-reg-" + t.name().toLowerCase());
        Label what = new Label(s);
        what.setWrapText(true);
        what.getStyleClass().add("gb-reg-text");
        HBox.setHgrow(what, Priority.ALWAYS);
        HBox row = new HBox(8, when, mark, what);
        row.setAlignment(Pos.TOP_LEFT);
        entries.getChildren().add(row);
        plain.addLast(time + "  " + s);
        while (plain.size() > KEEP) { plain.removeFirst(); entries.getChildren().remove(0); }
        if (!button.isSelected() && (t == Notice.Tone.ERROR || t == Notice.Tone.WARN)) {
            dot.getStyleClass().removeIf(c -> c.startsWith("gb-dot-"));
            dot.getStyleClass().add(t == Notice.Tone.ERROR ? "gb-dot-error" : "gb-dot-warn");
            dot.setVisible(true);
        }
    }

    private static Button small(String label, String ico) {
        Button b = new Button(label);
        b.setGraphic(Icons.of(ico, 14));
        b.setGraphicTextGap(6);
        b.getStyleClass().add("gb-quiet");
        return b;
    }

    private static void fx(Runnable r) {
        if (Platform.isFxApplicationThread()) r.run(); else Platform.runLater(r);
    }
}
