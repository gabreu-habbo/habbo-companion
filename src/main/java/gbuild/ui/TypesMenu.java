package gbuild.ui;

import gbuild.selection.TypeFilter;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.Popup;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * "Deixar de fora": a small button (filter icon, and how many types are out) that opens a list of the furni types in
 * reach (the room's, or the preset's in Importar) with their picture, name and count; ticking one leaves that type out.
 */
public final class TypesMenu {

    /** One furni type in the list: class, name players see, how many. */
    public record Entry(String cls, String name, int count) {}

    private final Button button = new Button();
    private final Label count = new Label();
    private final Popup popup = new Popup();
    private final VBox rows = new VBox(2);
    private final TextField search = new TextField();
    private final Label hint = new Label();
    private final ScrollPane scroll = new ScrollPane();
    private final Button clearAll = new Button("Incluir todos");

    private final TypeFilter filter;
    private final Supplier<List<Entry>> entries;
    private final LatePictures<Image> pictures;

    public TypesMenu(TypeFilter filter, Supplier<List<Entry>> entries, Function<String, Image> icon) {
        this.filter = filter;
        this.entries = entries;
        this.pictures = new LatePictures<>(icon);

        count.getStyleClass().add("gb-count");
        Label word = new Label("Tipos");
        HBox face = new HBox(6, Icons.of("filter", 15), word, Icons.of("chev", 14));
        face.setAlignment(Pos.CENTER);
        button.setGraphic(face);
        button.getStyleClass().addAll("gb-icon-btn", "gb-types-btn");
        button.setTooltip(new Tooltip("Deixar tipos de mobi de fora"));
        button.setOnAction(e -> toggle());

        Label title = new Label("Deixar de fora");
        title.getStyleClass().add("gb-card-title");
        hint.getStyleClass().add("gb-muted");
        hint.setWrapText(true);
        hint.setText("Os tipos marcados ficam fora da Área, do Quarto e do preset.");
        search.setPromptText("Procurar");
        search.textProperty().addListener((o, a, b) -> fill());
        clearAll.getStyleClass().add("gb-quiet");
        clearAll.setOnAction(e -> filter.clear());
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        HBox head = new HBox(8, title, grow, clearAll);
        head.setAlignment(Pos.CENTER_LEFT);

        scroll.setContent(rows);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(240);
        scroll.setMaxHeight(260);
        scroll.getStyleClass().add("gb-types-scroll");
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);

        VBox panel = new VBox(8, head, hint, search, scroll);
        panel.getStyleClass().addAll("gb-root", "gb-popup");
        panel.setPrefWidth(300);
        popup.getContent().add(panel);
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);

        filter.addListener(() -> javafx.application.Platform.runLater(this::refresh));
        refresh();
    }

    public Node node() { return button; }

    /** Count on the button; list again when open. */
    public void refresh() {
        int n = filter.size();
        count.setText(String.valueOf(n));
        button.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("active"), n > 0);
        button.getTooltip().setText(n == 0 ? "Deixar tipos de mobi de fora"
                : n + (n == 1 ? " tipo fica de fora" : " tipos ficam de fora") + ". Clique para mudar");
        clearAll.setVisible(n > 0);
        if (popup.isShowing()) fill();
    }

    private void fill() {
        String q = search.getText() == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
        List<Entry> all = new ArrayList<>(entries.get());
        for (String cls : filter.excluded())     // left out but not here: still listed, so it can come back
            if (all.stream().noneMatch(e -> e.cls().equals(cls))) all.add(new Entry(cls, cls, 0));
        all.sort((a, b) -> {
            boolean xa = filter.excluded(a.cls()), xb = filter.excluded(b.cls());
            if (xa != xb) return xa ? -1 : 1;
            return Integer.compare(b.count(), a.count());
        });
        search.setVisible(all.size() > 8);
        search.setManaged(all.size() > 8);
        rows.getChildren().clear();
        pictures.clear();
        for (Entry e : all) {
            if (!q.isEmpty() && !e.name().toLowerCase(Locale.ROOT).contains(q) && !e.cls().toLowerCase(Locale.ROOT).contains(q)) continue;
            rows.getChildren().add(row(e));
        }
        if (rows.getChildren().isEmpty()) {
            Label none = new Label(all.isEmpty() ? "Nenhum mobi aqui ainda." : "Nada encontrado.");
            none.getStyleClass().add("gb-muted");
            rows.getChildren().add(none);
        }
        scroll.setPrefViewportHeight(Math.min(240, rows.getChildren().size() * 38));
    }

    /** An icon finished loading: shows it in the open list. */
    public void iconsArrived() { pictures.arrived(); }

    private Node row(Entry e) {
        ImageView pic = new ImageView();
        pictures.show(e.cls(), pic::setImage);
        pic.setFitWidth(26);
        pic.setFitHeight(26);
        pic.setPreserveRatio(true);
        StackPane picBox = new StackPane(pic);
        picBox.setMinSize(30, 28);
        Label name = new Label(e.name());
        name.getStyleClass().add("gb-type-name");
        name.setMaxWidth(170);
        Label n = new Label(e.count() == 0 ? "" : "× " + e.count());
        n.getStyleClass().add("gb-muted");
        VBox text = new VBox(0, name, n);
        text.setAlignment(Pos.CENTER_LEFT);
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        CheckBox out = new CheckBox("Fora");
        out.setSelected(filter.excluded(e.cls()));
        out.setMinWidth(Region.USE_PREF_SIZE);
        out.setOnAction(ev -> filter.set(e.cls(), out.isSelected()));
        HBox h = new HBox(8, picBox, text, grow, out);
        h.setAlignment(Pos.CENTER_LEFT);
        h.getStyleClass().add("gb-type-row");
        if (out.isSelected()) h.getStyleClass().add("gb-type-out");
        return h;
    }

    private void toggle() {
        if (popup.isShowing()) { popup.hide(); return; }
        search.clear();
        fill();
        Region panel = (Region) popup.getContent().get(0);
        if (button.getScene() != null) panel.getStylesheets().setAll(button.getScene().getStylesheets());
        Bounds b = button.localToScreen(button.getBoundsInLocal());
        popup.show(button, b.getMinX(), b.getMaxY() + 6);
        Motion.drop(panel);
        double right = button.getScene().getWindow().getX() + button.getScene().getWindow().getWidth();
        if (popup.getX() + panel.getWidth() > right - 8)
            popup.setX(Math.max(button.getScene().getWindow().getX() + 8, right - panel.getWidth() - 8));
    }
}
