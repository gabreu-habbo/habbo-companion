package gbuild;

import extension.tools.GPresetImporter;
import extension.tools.postconfig.ItemSource;
import extension.tools.presetconfig.PresetConfig;
import extension.tools.presetconfig.PresetConfigUtils;
import furnidata.FurniDataTools;
import gbuild.assets.FurniVisuals;
import gbuild.ghost.FurniSizes;
import gbuild.ghost.GhostController;
import gbuild.ghost.GhostMode;
import gbuild.move.Direction;
import gbuild.move.MoveEngine;
import gbuild.move.StackTiles;
import gbuild.presets.Area;
import gbuild.presets.PresetPreview;
import gbuild.presets.PresetsController;
import gbuild.presets.TilePick;
import gbuild.room.FloorItemCache;
import gbuild.room.RoomModel;
import gbuild.room.RoomPacketBinder;
import gbuild.selection.*;
import gbuild.ui.HeightPad;
import gbuild.ui.Icons;
import gbuild.ui.MovePad;
import gbuild.wall.WallMover;
import gearth.extensions.ExtensionForm;
import gearth.extensions.ExtensionInfo;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;

import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Set;

@ExtensionInfo(
        Title = "G-Build",
        Description = "G-BuildTools + G-Presets com fantasma no jogo",
        Version = "1.0.5",
        Author = "-Gabreu (base: sirjonasxx)"
)
public class GBuild extends ExtensionForm {

    /** Root node injected from gbuild.fxml; the whole UI is built in code. */
    public BorderPane root;

    /** The screens: Personagem → Visual, Ações, No quarto, Extras; Build → Mover, Copiar, Parede, Apagar; Presets → Importar, Exportar. */
    enum Screen { VISUAL, ACOES, QUARTO, EXTRAS, MOVER, COPIAR, PAREDE, PREENCHER, APAGAR, IMPORTAR, EXPORTAR;
        boolean build() { return this == MOVER || this == COPIAR || this == PAREDE || this == PREENCHER || this == APAGAR; }
        /** Screens whose ghost is a preset placed by the importer (Colocar, Parar). */
        boolean placesPreset() { return this == IMPORTAR || this == PREENCHER; }
        boolean character() { return this == VISUAL || this == ACOES || this == QUARTO || this == EXTRAS; }
        String section() { return character() ? "charScreen" : build() ? "buildScreen" : "presetScreen"; }
        /** The sub tab a screen sits under: Copiar is a mode of the Mover tab. */
        Screen tab() { return this == COPIAR ? MOVER : this; }
    }

    final RoomModel room = new RoomModel();
    final Selection selection = new Selection();
    SelectionHighlighter look;
    InGameSelector picker;
    gbuild.selection.PacketSniffer sniffer;
    MoveEngine engine;
    final FloorItemCache items = new FloorItemCache();
    GhostController ghost;
    ScreenEffects screen;
    WallMover walls;
    /** The preset in the Importar list (its types feed "Deixar de fora"). */
    private volatile PresetConfig shownPreset;
    /** "Deixar de fora": types left out of Área, Quarto and the preset ghost; saved. */
    private final gbuild.selection.TypeFilter typeFilter = gbuild.selection.TypeFilter.load(setting("exclude", ""));
    /** Parede: the chosen item's position, to copy, paste or type. */
    private final TextField wallPos = new TextField();
    private final Button wallPosCopy = iconButton("copy", "Copiar a posição (e soltar este mobi)");
    private final Button wallPosPaste = iconButton("paste", "Colar: leva os mobis escolhidos para a posição copiada");
    private final Button ghostMirrorX = iconButton("flipx", "Espelhar ↔ (esquerda e direita)");
    private final Button ghostMirrorY = iconButton("flipy", "Espelhar ↕ (frente e fundo)");
    private final TilePick tilePick = new TilePick();
    private final FurniVisuals visuals = new FurniVisuals();
    private final gbuild.ui.TypesMenu typesMenu = new gbuild.ui.TypesMenu(typeFilter, this::typeEntries, visuals::icon);
    private gbuild.copy.GBuildPresetHost presetHost;
    private gbuild.copy.CopyRunner copyRunner;
    private PresetsController presets;
    private volatile String runLine = null;
    private volatile FurniSizes sizes = FurniSizes.ones();

    private Screen current = Screen.VISUAL;
    /** The Mover tab opens in the mode it was left in (Mover or Copiar). */
    private Screen moverMode = Screen.MOVER;
    private final ToggleGroup moverModes = new ToggleGroup();
    private final ToggleButton modeMove = withIcon(seg("Mover", moverModes), "move"),
            modeCopy = withIcon(seg("Copiar", moverModes), "copy");
    private boolean settingsOpen = false;

    // ---- header: profile, pin, settings ----
    private final javafx.scene.image.ImageView head = new javafx.scene.image.ImageView();
    private final Label userName = new Label("Desconectado");
    private final Label roomBadge = new Label("");
    private final Region roomDot = new Region();
    private final java.util.Map<Integer, String> roomNames = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile int roomId = -1;
    private final ToggleButton pin = iconToggle("pin", "Fixar por cima do jogo");
    /** Cortar o quarto: takes out the floor squares with no furni, after a confirmation. */
    private final Button cropBtn = withIcon(new Button("Cortar o quarto"), "crop");
    /** Waiting for "Cortar" or "Cancelar": the new floor and the door it keeps. */
    private gbuild.room.FloorCrop.Result cropPending;
    private int[] cropDoor;
    private final ToggleButton gear = iconToggle("gear", "Configurações");
    /** Ocultar: on, each furni clicked in the game turns invisible (only here); the X shows them all again. */
    private final ToggleButton hideBtn = iconToggle("eyeoff", "Ocultar mobis: ligue e clique nos mobis no jogo");
    private final Button showHidden = new Button();
    private gbuild.selection.Hider hider;

    // ---- navigation ----
    private final ToggleGroup tabs = new ToggleGroup(), subs = new ToggleGroup();
    private final ToggleButton tabChar = mainTab("PERSONAGEM", "user"), tabBuild = mainTab("BUILD", "grid"), tabPresets = mainTab("PRESETS", "package");

    // ---- character ----
    final gbuild.character.People people = new gbuild.character.People();
    private final gbuild.character.LookBook lookBook = new gbuild.character.LookBook(appDir().resolve("looks.json"));
    private final gbuild.character.CharacterActions charActions = new gbuild.character.CharacterActions(people, this::sendNamed, System::currentTimeMillis);
    private gbuild.character.CharacterView charView;
    private final VBox nav = new VBox();
    private final VBox content = new VBox(20);
    /** The screens scroll when the window is shorter than them (small screens, Windows zoom); the top and the bar stay. */
    private final javafx.scene.control.ScrollPane page = new javafx.scene.control.ScrollPane(content);
    private final HBox actionBar = new HBox(8);

    // ---- selection ----
    /** Clicks in the room pick furni (the chosen mode's blue dot blinks); off as soon as something else is done. */
    private boolean armed;
    private final gbuild.ui.ArmedDot dotMobis = new gbuild.ui.ArmedDot(), dotArea = new gbuild.ui.ArmedDot(), dotWall = new gbuild.ui.ArmedDot();
    private final Button clear = iconButton("x", "Limpar: tira a seleção e o fantasma (os mobis ficam no quarto)");
    /** Apagar: picks the chosen furni up to the inventory, after a second click to confirm. */
    private long deleteArmed;
    private final Label selCount = new Label("");
    /** How the selection is made: furni by furni, every furni between two squares, or the whole room (Exportar). */
    private final ToggleGroup pickBy = new ToggleGroup();
    private final ToggleButton pickMobis = armSeg("Mobis", "mobi", pickBy, dotMobis), pickArea = armSeg("Área", "lajota", pickBy, dotArea),
            pickRoom = armSeg("Quarto", "grid", pickBy, null);
    /** Parede: the one way to pick (wall furni), and Juntar (side by side on the wall). */
    private final ToggleButton pickWall = armSeg("Mobi de Parede", "wall", new ToggleGroup(), dotWall);
    private final Button wallJoin = withIcon(new Button("Juntar"), "row");
    // Preencher: one floor furni from the room, repeated over an area
    private final Button fillPick = withIcon(new Button("Escolher"), "pointer"), fillMark = withIcon(new Button("Marcar"), "area");
    private final Label fillPieceInfo = new Label(), fillAreaInfo = new Label();
    private volatile gbuild.room.FloorFurni fillPiece;
    private volatile String fillCls;
    private final Label roomInfo = new Label("");

    // ---- adjusting ----
    /** Parede: arrows move the anchor square (leaves the wall) or only the pixels. */
    private final ToggleGroup wallSide = new ToggleGroup();
    private final ToggleButton wallLeft = side("E", wallSide), wallRight = side("D", wallSide);
    /** Manter seleção (lock): after Alocar the furni stay chosen and their ghost is back at once. */
    private final ToggleButton keepSel = iconToggle("lock",
            "Manter a seleção: depois de Alocar, os mobis continuam escolhidos e o fantasma volta pronto para mover de novo");
    /** Build Tools' poster mover: the square (w=) pad and the pixel (l=) pad. */
    private gbuild.ui.WallPad wallSpot, wallNudge;
    private MovePad pad;
    private HeightPad heightPad;
    private final Button ghostCcw = iconButton("ccw", "Girar à esquerda"), ghostCw = iconButton("cw", "Girar à direita");
    /** While a ghost is out: show only the ghost, the originals hidden (client only). */
    private final gbuild.ui.Switch hideOriginals = new gbuild.ui.Switch();
    /** Parede: the white line around the chosen wall furni, on or off. */
    private final gbuild.ui.Switch wallLine = new gbuild.ui.Switch();
    private HBox ghostLine;
    private final Label ghostStatus = new Label("");

    // ---- actions ----
    private final Label undoCount = new Label("");
    private final Button undoBtn = new Button();
    /** The screen's main action, big and yellow at the right of the bar; its words say what it will do. */
    private final Button mainBtn = new Button();
    private Runnable mainRun = () -> { };
    private final Button ghostCancel = gbuild.ui.Blocks.quiet(withIcon(new Button("Cancelar"), "x"));
    private final Button stop = withIcon(new Button("Parar"), "stop");

    // ---- Importar ----
    private final ComboBox<String> presetList = new ComboBox<>();
    private final TextField presetSearch = new TextField();
    private java.util.List<String> allPresets = java.util.List.of();
    private boolean filteringPresets;
    private final Button presetRefresh = iconButton("refresh", "Atualizar lista");
    private final PresetPreview preview = new PresetPreview(368, 150);
    private final Label presetInfo = new Label("");
    private final ToggleGroup presetWhere = new ToggleGroup();
    private final ToggleButton presetClick = withIcon(seg("Escolher local", presetWhere), "pointer");
    private final ToggleButton presetFit = withIcon(seg("Lugar original", presetWhere), "mappin");
    private final gbuild.ui.Switch presetDirect = new gbuild.ui.Switch();
    private final TextArea presetFloor = codeArea();
    private final Button presetFloorCopy = copyButton(presetFloor::getText);

    // ---- Exportar ----
    private final TextField presetName = new TextField();
    /** The maquete of what Salvar preset would keep. */
    private final PresetPreview exportPreview = new PresetPreview(368, 150);
    private String exportShown = "";
    private final TextArea floorCode = codeArea();
    private final Button floorCopy = copyButton(floorCode::getText);

    // ---- settings ----
    private static final String[] SOURCE_LABELS = {"Inventário primeiro", "Só inventário", "CA primeiro", "Só CA"};
    private static final ItemSource[] SOURCES = {
            ItemSource.PREFER_INVENTORY, ItemSource.ONLY_INVENTORY, ItemSource.PREFER_BC, ItemSource.ONLY_BC};
    private static final String[] SOURCE_HINTS = {"O que faltar vem do CA", "Nunca usa o CA", "O que faltar vem do inventário", "Nunca usa o inventário"};
    private static final String[][] SOURCE_ICONS = {{"inventory", "builders"}, {"inventory"}, {"builders", "inventory"}, {"builders"}};
    /** Where copies and presets take their furni from: one option card each, with the inventory and CA icons. */
    private final ToggleGroup sourceGroup = new ToggleGroup();
    private final ToggleButton[] sourceOptions = new ToggleButton[SOURCES.length];
    private final gbuild.ui.Switch copyIncomplete = new gbuild.ui.Switch();
    private final gbuild.ui.Switch animations = new gbuild.ui.Switch(true);
    private final gbuild.ui.Slide mainPill = new gbuild.ui.Slide("gb-main-pill", false);
    private final gbuild.ui.Slide subLine = new gbuild.ui.Slide("gb-sub-line", true);
    private final Button importGPresets = withIcon(new Button("Importar presets de uma pasta"), "download");
    /** Configurações › Entrada: the keys in use, the ones being edited (saved with Salvar alterações), the one recording. */
    private gbuild.keys.KeyMap keyMap = gbuild.keys.KeyMap.load(setting("keys", null));
    private gbuild.keys.KeyMap keyDraft = keyMap.copy();
    private boolean entradaOpen = false;
    private gbuild.keys.KeyMap.Action recording;
    /** Personagem › Extras. */
    private final gbuild.character.Extras extras = new gbuild.character.Extras(this::sendNamed, k -> setting(k, null), GBuild::saveSetting);
    /** The stack tile chooser (Configurações): used by the ghost and by Importar. */
    private final gbuild.ui.TileMenu tileMenu = new gbuild.ui.TileMenu(
            cls -> visuals.drawing(cls, 0),
            type -> (int) room.floor().stream().filter(f -> f.typeId() == type).count(),
            () -> ghost == null ? "Conecte o G-Build ao jogo para ver as lajotas do quarto." : ghost.tileInfo(),
            this::tileInUse, this::chooseTile, this::chooseSteps);
    private static final String SETTINGS = "gbuild.json";

    // ---- footer ----
    private final gbuild.ui.NoticeBar notices = new gbuild.ui.NoticeBar("Entre num quarto para começar.");

    public void initialize() {
        visuals.setOnIcon(() -> Platform.runLater(() -> { preview.redraw(); exportPreview.redraw(); tileMenu.refresh(); typesMenu.iconsArrived(); }));
        preview.setPictures(visuals::drawing, visuals::underlay);
        exportPreview.setPictures(visuals::drawing, visuals::underlay);
        exportPreview.clear("Escolha os mobis para ver o preset");
        pad = new MovePad(this::onMove);
        wallSpot = new gbuild.ui.WallPad(true, this::onWallMove);
        wallNudge = new gbuild.ui.WallPad(false, this::onWallMove);
        heightPad = new HeightPad(this::onHeight);

        tabChar.setToggleGroup(tabs);
        tabBuild.setToggleGroup(tabs);
        tabPresets.setToggleGroup(tabs);
        tabs.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) { was.setSelected(true); return; }
            if (now == tabChar && !current.character()) show(Screen.valueOf(setting("charScreen", "VISUAL")));
            else if (now == tabBuild && !current.build()) show(Screen.valueOf(setting("buildScreen", "MOVER")));
            else if (now == tabPresets && (current.build() || current.character())) show(Screen.valueOf(setting("presetScreen", "IMPORTAR")));
        });
        charView = new gbuild.character.CharacterView(people, lookBook, charActions, () -> hotelHost, this::status);
        people.addListener(() -> Platform.runLater(() -> { if (current.character()) charView.refresh(); }));
        charView.setOnChange(() -> { if (current.character() && !settingsOpen) render(); });
        java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "gbuild-extras"); t.setDaemon(true); return t; })
                .scheduleAtFixedRate(() -> { try { extras.tick(System.currentTimeMillis()); } catch (RuntimeException ignored) { } }, 5, 5, java.util.concurrent.TimeUnit.SECONDS);
        hideBtn.setOnAction(e -> {
            if (picker == null || hider == null) { hideBtn.setSelected(false); log("Conecte o G-Build ao jogo primeiro."); return; }
            boolean on = hideBtn.isSelected();
            picker.setHideClick(on ? hider::hide : null);
            status(on ? "Ocultar ligado: clique nos mobis no jogo para escondê-los. Clique de novo aqui para desligar."
                    : "Ocultar desligado. Os mobis escondidos continuam escondidos até você clicar no X.");
        });
        showHidden.setOnAction(e -> {
            if (hider == null) return;
            int n = hider.count();
            hider.showAll();
            status(n == 1 ? "1 mobi voltou a aparecer." : n + " mobis voltaram a aparecer.");
        });
        gear.setOnAction(e -> {
            selectionOff();
            settingsOpen = gear.isSelected();
            if (!settingsOpen) { keyDraft = keyMap.copy(); recording = null; }
            render();
            if (settingsOpen) gbuild.ui.Motion.spin(gear.getGraphic(), 90);
            gbuild.ui.Motion.enter(content, settingsOpen ? 24 : -24, 0);
        });
        pin.setSelected(Boolean.parseBoolean(setting("pin", "false")));
        cropBtn.setOnAction(e -> askCrop());
        pin.getGraphic().setRotate(pin.isSelected() ? 35 : 0);
        pin.setOnAction(e -> {
            gbuild.ui.Motion.tilt(pin.getGraphic(), pin.isSelected() ? 35 : 0);
            saveSetting("pin", pin.isSelected());
            if (primaryStage != null) primaryStage.setAlwaysOnTop(pin.isSelected());
        });
        Platform.runLater(() -> { if (primaryStage != null) primaryStage.setAlwaysOnTop(pin.isSelected()); });

        // the bottom of the screens stays free for the notice pill, so it never covers anything
        content.setStyle("-fx-padding: 16 16 " + (int) (12 + gbuild.ui.NoticeBar.STRIP) + " 16;");
        actionBar.getStyleClass().add("gb-actionbar");
        actionBar.setAlignment(Pos.CENTER_LEFT);
        mainBtn.getStyleClass().addAll("gb-primary", "gb-main");
        mainBtn.setMaxWidth(Double.MAX_VALUE);
        mainBtn.setMinWidth(0);
        HBox.setHgrow(mainBtn, Priority.ALWAYS);
        mainBtn.setOnAction(e -> mainRun.run());
        nav.setStyle("-fx-padding: 0 16 0 16;");
        nav.widthProperty().addListener((o, a, b) -> narrowTabs());
        page.setFitToWidth(true);
        page.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.AS_NEEDED);
        page.setVbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.AS_NEEDED);
        page.setFocusTraversable(false);
        page.getStyleClass().add("gb-page");
        // the shortcuts come before the scrolling (arrows, space) so the pads keep working
        page.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, this::shortcut);
        StackPane middle = new StackPane(page, notices.toasts());
        StackPane.setAlignment(notices.toasts(), Pos.BOTTOM_CENTER);
        notices.setOnResize(() -> Platform.runLater(this::fitWindow));
        root.setTop(new VBox(header(), nav));
        root.setCenter(middle);
        root.setBottom(new VBox(notices.panel(), actionBar));

        setupShared();
        setupGhostScreens();
        setupImport();
        setupFill();
        setupExport();
        setupSettings();
        setupKeys();

        show(Screen.valueOf(setting("screen", "VISUAL")));
    }

    // ---------------------------------------------------------------- building blocks

    private static <T extends ButtonBase> T withIcon(T b, String icon) {
        return gbuild.ui.Blocks.withIcon(b, icon);
    }

    private static Button iconButton(String icon, String tip) {
        Button b = new Button();
        b.setGraphic(Icons.of(icon, 16));
        b.getStyleClass().add("gb-icon-btn");
        b.setTooltip(new Tooltip(tip));
        return b;
    }

    private static ToggleButton iconToggle(String icon, String tip) {
        ToggleButton b = new ToggleButton();
        b.setGraphic(Icons.of(icon, 16));
        b.getStyleClass().add("gb-icon-btn");
        b.setTooltip(new Tooltip(tip));
        return b;
    }

    /**
     * A way of picking (Mobis, Área, Mobi de Parede) that is also its own on switch: the first click chooses it, a
     * click on the chosen one arms it (its blue dot blinks) or disarms it. Quarto has no dot: a click picks the room.
     */
    private ToggleButton armSeg(String text, String icon, ToggleGroup g, gbuild.ui.ArmedDot dot) {
        ToggleButton t = new ToggleButton();
        Label l = new Label(text);
        HBox face = dot == null ? new HBox(6, Icons.of(icon, 16), l) : new HBox(6, Icons.of(icon, 16), l, dot);
        face.setAlignment(Pos.CENTER);
        t.setGraphic(face);
        t.getStyleClass().add("gb-seg");
        t.setToggleGroup(g);
        t.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(t, Priority.ALWAYS);
        t.setOnAction(e -> {
            if (t.isSelected()) return;               // another mode was chosen: the group's listener takes it
            t.setSelected(true);                      // a click on the chosen mode
            if (dot != null) setArmed(!armed);
            else if (t == pickRoom) selectWholeRoom();
        });
        return t;
    }

    private static ToggleButton mainTab(String text, String icon) {
        ToggleButton t = withIcon(new ToggleButton(text), icon);
        t.getStyleClass().add("gb-main-tab");
        t.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(t, Priority.ALWAYS);
        return t;
    }

    /** A small square letter switch (E/D: which wall a wall furni hangs on). */
    private static ToggleButton side(String text, ToggleGroup g) {
        ToggleButton t = new ToggleButton(text);
        t.getStyleClass().add("gb-side");
        t.setToggleGroup(g);
        return t;
    }

    private static ToggleButton seg(String text, ToggleGroup g) {
        ToggleButton t = new ToggleButton(text);
        t.getStyleClass().add("gb-seg");
        t.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(t, Priority.ALWAYS);
        t.setToggleGroup(g);
        t.setOnAction(e -> { if (!t.isSelected()) t.setSelected(true); });
        return t;
    }

    private static HBox segmented(ToggleButton... b) {
        HBox h = new HBox(4, b);
        h.getStyleClass().add("gb-segmented");
        h.setAlignment(Pos.CENTER);
        gbuild.ui.Slide.block(h, b);
        return h;
    }

    private static TextArea codeArea() {
        TextArea a = new TextArea();
        a.setEditable(false);
        a.setPrefRowCount(4);
        a.getStyleClass().add("gb-code");
        return a;
    }

    private Button copyButton(java.util.function.Supplier<String> text) {
        Button b = withIcon(new Button("Copiar código"), "copy");
        b.getStyleClass().add("gb-quiet");
        b.setOnAction(e -> {
            ClipboardContent c = new ClipboardContent();
            c.putString(text.get());
            Clipboard.getSystemClipboard().setContent(c);
            status("Piso copiado.");
        });
        return b;
    }

    /** A titled block of the screen; {@code right} goes at the end of the title line. */
    private static VBox card(String title, Node right, Node... body) {
        return gbuild.ui.Blocks.card(title, right, body);
    }

    private static HBox row(Node... n) {
        return gbuild.ui.Blocks.row(n);
    }

    private static <T extends Region> T wide(T n) {
        return gbuild.ui.Blocks.wide(n);
    }

    private static Region grow() {
        return gbuild.ui.Blocks.grow();
    }

    private static Region divider() {
        Region r = new Region();
        r.getStyleClass().add("gb-vdivider");
        return r;
    }

    private static Label muted(String text) {
        return gbuild.ui.Blocks.muted(text);
    }

    private Node header() {
        // only the head, cropped to its drawing so it sits centred next to the name; a plain user icon until it loads
        head.setFitWidth(30);
        head.setFitHeight(30);
        head.setPreserveRatio(true);
        head.setSmooth(false);
        Node placeholder = Icons.of("user", 20);
        placeholder.visibleProperty().bind(head.imageProperty().isNull());
        StackPane face = new StackPane(placeholder, head);
        face.getStyleClass().add("gb-head-ring");
        face.setMinSize(36, 36);
        face.setPrefSize(36, 36);
        face.setMaxSize(36, 36);
        face.setCursor(javafx.scene.Cursor.HAND);
        face.setOnMouseClicked(e -> toggleSpin());
        Tooltip.install(face, new Tooltip("Clique para girar"));
        userName.getStyleClass().add("gb-name");
        roomBadge.getStyleClass().add("gb-room");
        roomDot.getStyleClass().add("gb-dot");
        roomDot.setMinSize(6, 6);
        roomDot.setMaxSize(6, 6);
        HBox where = new HBox(5, roomDot, roomBadge);
        where.setAlignment(Pos.CENTER_LEFT);
        VBox who = new VBox(1, userName, where);
        who.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(who, Priority.ALWAYS);
        who.setMinWidth(0);
        for (ToggleButton b : new ToggleButton[]{pin, hideBtn, gear}) {
            b.getStyleClass().add("gb-quiet");
            b.setGraphic(Icons.of(b == pin ? "pin" : b == hideBtn ? "eyeoff" : "gear", 18));
        }
        javafx.scene.Node xMark = Icons.of("x", 9);
        xMark.setTranslateX(-1);   // the glyph sits a pixel low and right of the circle's center
        xMark.setTranslateY(-1);
        showHidden.setGraphic(xMark);
        showHidden.getStyleClass().add("gb-hide-x");
        showHidden.setFocusTraversable(false);
        showHidden.setVisible(false);
        showHidden.setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
        showHidden.setAlignment(Pos.CENTER);
        showHidden.setMinSize(16, 16);
        showHidden.setMaxSize(16, 16);
        StackPane hideWrap = new StackPane(hideBtn, showHidden);
        StackPane.setAlignment(showHidden, Pos.TOP_RIGHT);
        showHidden.setTranslateX(4);
        showHidden.setTranslateY(-2);
        HBox tools = new HBox(4, pin, hideWrap, gear);
        tools.setAlignment(Pos.CENTER_RIGHT);
        HBox h = new HBox(12, face, who, tools);
        h.setAlignment(Pos.CENTER_LEFT);
        h.getStyleClass().add("gb-header");
        return h;
    }

    private volatile String hotelHost;

    private volatile String figure;
    /** The head in each direction (index = direction), cropped; filled as they load. */
    private final javafx.scene.image.Image[] heads = new javafx.scene.image.Image[8];
    private javafx.animation.Timeline spin;
    private int spinStep = 0;

    /** Shows the player's head at rest (diagonal); the other directions load the first time it spins. */
    private void showHead(String fig) {
        figure = fig;
        java.util.Arrays.fill(heads, null);
        stopSpin();
        loadHead(2, gbuild.profile.Profile.headUrl(fig, hotelHost, 2));
    }

    /** Click on the head: it turns round and round until clicked again, then rests at the diagonal. */
    private void toggleSpin() {
        if (spin != null) { stopSpin(); return; }
        if (figure == null) return;
        for (int d = 0; d < 8; d++) if (heads[d] == null) loadHead(d, gbuild.profile.Profile.headUrl(figure, hotelHost, d));
        spinStep = 0;
        spin = new javafx.animation.Timeline(new javafx.animation.KeyFrame(javafx.util.Duration.millis(140), e -> {
            for (int tries = 0; tries < 8; tries++) {
                spinStep = (spinStep + 1) % gbuild.profile.Profile.SPIN.length;
                javafx.scene.image.Image img = heads[gbuild.profile.Profile.SPIN[spinStep]];
                if (img != null) { head.setImage(img); break; }
            }
        }));
        spin.setCycleCount(javafx.animation.Animation.INDEFINITE);
        spin.play();
    }

    private void stopSpin() {
        if (spin != null) spin.stop();
        spin = null;
        if (heads[2] != null) head.setImage(heads[2]);
    }

    /** Loads one head picture in the background and keeps only its drawing (the picture has wide empty margins). */
    private void loadHead(int dir, String url) {
        javafx.scene.image.Image img = new javafx.scene.image.Image(url, true);
        img.progressProperty().addListener((o, was, now) -> {
            if (now.doubleValue() < 1 || img.isError() || img.getPixelReader() == null) return;
            int w = (int) img.getWidth(), h = (int) img.getHeight();
            int[] argb = new int[w * h];
            img.getPixelReader().getPixels(0, 0, w, h, javafx.scene.image.PixelFormat.getIntArgbInstance(), argb, 0, w);
            int[] b = gbuild.profile.Profile.opaqueBounds(argb, w, h);
            if (b == null) return;
            heads[dir] = new javafx.scene.image.WritableImage(img.getPixelReader(), b[0], b[1], b[2], b[3]);
            if (dir == 2 && spin == null) head.setImage(heads[dir]);
        });
    }

    // ---------------------------------------------------------------- cortar o quarto

    /** Works out the cut (the door comes from the game when not known yet), then asks before doing it. */
    private void askCrop() {
        if (!room.inRoom()) { log("Entre num quarto para cortar o piso."); return; }
        int[] known = room.door();
        if (known != null) { showCrop(known); return; }
        java.util.concurrent.CompletableFuture<int[]> door = room.nextDoor();
        sendToServer(new HPacket("GetRoomEntryTile", HMessage.Direction.TOSERVER));
        status("Vendo onde fica a porta...");
        door.orTimeout(4, java.util.concurrent.TimeUnit.SECONDS).whenComplete((d, err) -> Platform.runLater(() -> {
            if (d == null) log("O jogo não disse onde fica a porta. Tente de novo.");
            else showCrop(d);
        }));
    }

    private void showCrop(int[] door) {
        java.util.Set<Long> keep = new java.util.HashSet<>();
        for (gbuild.room.FloorFurni f : room.floor())
            for (int[] t : gbuild.ghost.Footprint.of(f.x(), f.y(), f.rot(), sizes.dims(f.typeId())).tiles())
                keep.add(gbuild.room.FloorCrop.key(t[0], t[1]));
        for (gbuild.room.WallFurni w : room.wall())
            if (w.loc() != null) keep.add(gbuild.room.FloorCrop.key(w.loc().x(), w.loc().y()));
        gbuild.room.FloorCrop.Result r = gbuild.room.FloorCrop.crop(room.floorCode(), keep, door[0], door[1], door[2]);
        if (r.removed() == 0) { log("Nada para cortar: todo o piso tem mobis."); return; }
        cropPending = r;
        cropDoor = door;
        render();
    }

    private Node cropCard() {
        int n = cropPending.removed();
        Label text = muted("Some " + n + (n == 1 ? " quadrado" : " quadrados") + " de piso sem mobis. Ficam a porta, "
                + "o quadrado da frente dela e todo quadrado com mobi de chão ou de parede. O quarto recarrega para quem está nele.");
        Button copyOld = withIcon(new Button("Copiar piso atual"), "clipboard");
        copyOld.getStyleClass().add("gb-quiet");
        copyOld.setTooltip(new Tooltip("Guarda o código do piso de agora, para voltar no editor de piso se precisar"));
        copyOld.setOnAction(e -> {
            javafx.scene.input.ClipboardContent c = new javafx.scene.input.ClipboardContent();
            c.putString(room.floorCode());
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(c);
            status("Piso atual copiado.");
        });
        Button cancel = new Button("Cancelar");
        cancel.setOnAction(e -> { cropPending = null; render(); });
        Button cut = withIcon(new Button("Cortar"), "crop");
        cut.getStyleClass().add("gb-delete");
        cut.setOnAction(e -> doCrop());
        HBox buttons = new HBox(8, copyOld, grow(), cancel, cut);
        buttons.setAlignment(Pos.CENTER_LEFT);
        VBox card = card("Cortar o quarto?", null, text, buttons);
        card.getStyleClass().add("gb-confirm");
        return card;
    }

    private void doCrop() {
        gbuild.room.FloorCrop.Result r = cropPending;
        int[] d = cropDoor;
        cropPending = null;
        render();
        if (r == null || d == null) return;
        String before = room.floorCode();
        sendToServer(new HPacket("UpdateFloorProperties", HMessage.Direction.TOSERVER,
                r.code().replace("\n", "\r"), d[0], d[1], d[2], room.wallThickness(), room.floorThickness(), room.wallHeight()));
        log("Cortando o piso: " + r.removed() + " quadrados a menos...");
        Thread t = new Thread(() -> {
            sleepQuietly(6000);
            String after = room.floorCode();
            Platform.runLater(() -> log(!after.isEmpty() && !after.equals(before) ? "Piso cortado."
                    : "O jogo não mudou o piso. Só o dono do quarto pode cortar o piso."));
        }, "gbuild-crop");
        t.setDaemon(true);
        t.start();
    }

    // ---------------------------------------------------------------- screens

    /** Picking turns itself off as soon as something else is done. */
    private void selectionOff() { if (armed) arm(false, true); }

    private void setArmed(boolean on) { arm(on, true); }

    /** Arms or disarms the chosen mode: Mobis and Mobi de Parede pick by clicking furni, Área waits for two corners. */
    private void arm(boolean on, boolean say) {
        if (on && picker == null) { log("Conecte o G-Build ao jogo primeiro."); on = false; }
        armed = on;
        boolean area = current != Screen.PAREDE && pickArea.isSelected();
        if (picker != null) picker.setSelectionMode(on && !area);
        if (!on) tilePick.cancel();
        dotMobis.set(on && current != Screen.PAREDE && pickMobis.isSelected());
        dotArea.set(on && area);
        dotWall.set(on && current == Screen.PAREDE);
        if (on && area) markArea();
        else if (say) status(on ? (current == Screen.PAREDE ? "Clique nos mobis de parede no quarto." : "Clique nos mobis no quarto.")
                : "Seleção desligada.");
        refresh();
    }

    /** Below this width the tab names would be cut ("PERSONAG…"): the tabs drop their icons instead. */
    private static final double NARROW_NAV = 366;

    /** The three main tabs drop their icons only when the window itself is too narrow for them. */
    static boolean mainTabsNarrow(double inner) { return inner < NARROW_NAV; }

    /** The sub tabs drop theirs by how many there are (Build's five need more room than four). */
    static boolean subTabsNarrow(double inner, int subs) { return inner < NARROW_NAV * Math.max(4, subs) / 4.0; }

    private void narrowTabs() {
        if (nav.getWidth() <= 0) return;
        double inner = nav.getWidth() - nav.snappedLeftInset() - nav.snappedRightInset();
        int subs = nav.lookupAll(".gb-sub-tab").size();
        javafx.scene.control.ContentDisplay text = javafx.scene.control.ContentDisplay.TEXT_ONLY,
                icon = javafx.scene.control.ContentDisplay.LEFT;
        javafx.scene.control.ContentDisplay main = mainTabsNarrow(inner) ? text : icon, sub = subTabsNarrow(inner, subs) ? text : icon;
        for (ToggleButton t : new ToggleButton[]{tabChar, tabBuild, tabPresets}) t.setContentDisplay(main);
        for (Node n : nav.lookupAll(".gb-sub-tab")) if (n instanceof ToggleButton t) t.setContentDisplay(sub);
    }

    private ToggleButton subTab(String text, String icon, Screen s) {
        ToggleButton t = new ToggleButton(text);
        t.setGraphic(Icons.of(icon, 15));
        t.getStyleClass().add("gb-sub-tab");
        t.setMaxWidth(Double.MAX_VALUE);
        GridPane.setFillWidth(t, true);
        t.setToggleGroup(subs);
        t.setSelected(s == current.tab());
        t.setOnAction(e -> { if (!t.isSelected()) t.setSelected(true); else show(s == Screen.MOVER ? moverMode : s); });
        return t;
    }

    /** Each screen picks only its kind of furni in the game. */
    private void pickKinds() {
        if (picker == null) return;
        picker.setKinds(switch (current) {
            case PAREDE -> gbuild.selection.InGameSelector.Kinds.WALL;
            case APAGAR, EXPORTAR -> gbuild.selection.InGameSelector.Kinds.BOTH;
            default -> gbuild.selection.InGameSelector.Kinds.FLOOR;
        });
    }

    /** Switches screen: the ghost follows the screen (Mover/Copiar = its mode; leaving Build or Importar puts it away). */
    private void show(Screen s) {
        Screen was = current;
        current = s;
        if (s.tab() == Screen.MOVER) moverMode = s;
        saveSetting("screen", s.name());
        saveSetting(s.section(), s.name());
        boolean rearm = armed && was != s && picks(s);
        if (armed) arm(false, !rearm);
        if (ghost != null && !running()) {
            if (was != s) {
                if (ghost.active()) ghost.cancel();
                if (screen != null) screen.clearSelection(); else selection.clear();
            }
            if (s == Screen.MOVER || s == Screen.COPIAR) ghost.setMode(s == Screen.COPIAR ? GhostMode.COPY : GhostMode.MOVE);
        }
        pickKinds();
        if (s != Screen.EXPORTAR && pickRoom.isSelected()) pickMobis.setSelected(true);
        tilePick.cancel();
        disarmDelete();
        settingsOpen = false;
        gear.setSelected(false);
        render();
        if (was != s) gbuild.ui.Motion.enter(content, Integer.signum(s.ordinal() - was.ordinal()) * 24, 0);
        if (rearm && !(s == Screen.EXPORTAR && pickRoom.isSelected())) arm(true, false);
        if (was != s) page.setVvalue(0);                 // a new screen starts at its top
        narrowTabs();
    }

    /** Screens that pick furni in the room (the blue light can stay on when moving between them). */
    private static boolean picks(Screen s) {
        return s == Screen.MOVER || s == Screen.COPIAR || s == Screen.PAREDE || s == Screen.APAGAR || s == Screen.EXPORTAR;
    }

    private void render() {
        if (settingsOpen) {
            Button back = gbuild.ui.Blocks.quiet(iconButton("back", "Voltar"));
            back.setOnAction(e -> closeSettings());
            Label title = new Label("CONFIGURAÇÕES");
            title.getStyleClass().add("gb-screen-title");
            HBox h = new HBox(8, back, title);
            h.setAlignment(Pos.CENTER_LEFT);
            h.getStyleClass().add("gb-settings-head");
            nav.getChildren().setAll(h);
            content.getChildren().setAll(settingsScreen());
        } else {
            (current.character() ? tabChar : current.build() ? tabBuild : tabPresets).setSelected(true);
            HBox main = new HBox(4, tabChar, tabBuild, tabPresets);
            main.getStyleClass().add("gb-main-tabs");
            mainPill.attach(main, "main", java.util.List.of(tabChar, tabBuild, tabPresets),
                    () -> current.character() ? 0 : current.build() ? 1 : 2);
            Node[] now = current.character()
                    ? new Node[]{subTab("Visual", "shirt", Screen.VISUAL), subTab("Ações", "hand", Screen.ACOES),
                    subTab("No quarto", "users", Screen.QUARTO), subTab("Extras", "sparkle", Screen.EXTRAS)}
                    : current.build()
                    ? new Node[]{subTab("Mover", "move", Screen.MOVER),
                    subTab("Parede", "wall", Screen.PAREDE), subTab("Preencher", "lajota", Screen.PREENCHER),
                    subTab("Apagar", "trash", Screen.APAGAR)}
                    : new Node[]{subTab("Importar", "download", Screen.IMPORTAR), subTab("Exportar", "upload", Screen.EXPORTAR)};
            GridPane sub = new GridPane();
            for (int i = 0; i < now.length; i++) {
                ColumnConstraints c = new ColumnConstraints();
                c.setPercentWidth(100.0 / now.length);
                sub.getColumnConstraints().add(c);
                sub.add(now[i], i, 0);
            }
            sub.getStyleClass().add("gb-sub-tabs");
            Screen[] order = current.character() ? new Screen[]{Screen.VISUAL, Screen.ACOES, Screen.QUARTO, Screen.EXTRAS}
                    : current.build() ? new Screen[]{Screen.MOVER, Screen.PAREDE, Screen.PREENCHER, Screen.APAGAR}
                    : new Screen[]{Screen.IMPORTAR, Screen.EXPORTAR};
            subLine.attach(sub, current.character() ? "char" : current.build() ? "build" : "presets",
                    java.util.Arrays.stream(now).map(n -> (javafx.scene.layout.Region) n).toList(),
                    () -> java.util.Arrays.asList(order).indexOf(current.tab()));
            nav.getChildren().setAll(main, sub);
            content.getChildren().setAll(switch (current) {
                case VISUAL -> charView.visual();
                case ACOES -> charView.actions();
                case QUARTO -> charView.room();
                case EXTRAS -> gbuild.character.ExtrasView.build(extras, this::status);
                case MOVER, COPIAR -> ghostScreen();
                case PAREDE -> wallScreen();
                case APAGAR -> new Node[]{selectionCard(false), section("Quarto", null, row(wide(cropBtn)))};
                case IMPORTAR -> importScreen();
                case PREENCHER -> fillScreen();
                case EXPORTAR -> exportScreen();
            });
            if (current.character()) charView.refresh();
        }
        if (cropPending != null) content.getChildren().add(0, cropCard());
        refresh();
        actionBar.getChildren().setAll(actions());
        Platform.runLater(this::fitWindow);
    }

    private void closeSettings() {
        gear.setSelected(false);
        settingsOpen = false;
        keyDraft = keyMap.copy();
        recording = null;
        render();
        gbuild.ui.Motion.enter(content, -24, 0);
    }

    /** As tall as the screen needs, but never past the screen: what does not fit scrolls. */
    private void fitWindow() {
        if (primaryStage == null || primaryStage.getScene() == null) return;
        primaryStage.sizeToScene();
        javafx.collections.ObservableList<javafx.stage.Screen> on = javafx.stage.Screen.getScreensForRectangle(
                primaryStage.getX(), primaryStage.getY(), Math.max(1, primaryStage.getWidth()), Math.max(1, primaryStage.getHeight()));
        javafx.geometry.Rectangle2D a = (on.isEmpty() ? javafx.stage.Screen.getPrimary() : on.get(0)).getVisualBounds();
        gbuild.ui.WindowFit.Box f = gbuild.ui.WindowFit.fit(
                new gbuild.ui.WindowFit.Box(primaryStage.getX(), primaryStage.getY(), primaryStage.getWidth(), primaryStage.getHeight()),
                new gbuild.ui.WindowFit.Box(a.getMinX(), a.getMinY(), a.getWidth(), a.getHeight()));
        if (f.w() != primaryStage.getWidth()) primaryStage.setWidth(f.w());
        if (f.h() != primaryStage.getHeight()) primaryStage.setHeight(f.h());
        if (f.x() != primaryStage.getX()) primaryStage.setX(f.x());
        if (f.y() != primaryStage.getY()) primaryStage.setY(f.y());
    }

    private static String mobis(int n) { return n + (n == 1 ? " mobi" : " mobis"); }

    /** A titled part of the screen; {@code right} goes at the end of the title line. */
    private static VBox section(String title, Node right, Node... body) { return card(title, right, body); }

    private static HBox option(String icon, String name, String sub, Node control) {
        return gbuild.ui.Blocks.option(icon, name, sub, control);
    }

    /** {@code n} with the selection count as a yellow badge on its top-left corner. */
    private StackPane badged(Node n) {
        selCount.getStyleClass().setAll("label", "gb-badge");
        selCount.setMouseTransparent(true);
        StackPane s = new StackPane(n, selCount);
        StackPane.setAlignment(selCount, Pos.TOP_LEFT);
        selCount.setTranslateX(-4);
        selCount.setTranslateY(-8);
        s.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        return s;
    }

    /** Escolher: the ways of picking (each is its own on switch), Tipos with the count, and clear. */
    private Node selectionCard(boolean export) {
        if (current == Screen.PAREDE)
            return section("Escolher", null, row(wide(segmented(pickWall)), keepSel, badged(wallJoin), clear));
        HBox how = wide(export ? segmented(pickMobis, pickArea, pickRoom) : segmented(pickMobis, pickArea));
        if (export) {
            VBox v = section("O que salvar", row(badged(typesMenu.node()), clear), row(how, keepSel));
            if (pickRoom.isSelected()) v.getChildren().add(roomInfo);
            return v;
        }
        return section("Escolher", null, row(how, keepSel, badged(typesMenu.node()), clear));
    }

    private static VBox padWithName(String name, Node pad) {
        Label l = new Label(name);
        l.getStyleClass().add("gb-pad-label");
        VBox v = new VBox(8, l, pad);
        v.setAlignment(Pos.TOP_CENTER);
        return v;
    }

    /** Ajustar: arrows (the distance in their middle), height and turning; for wall furni, the two wall pads. */
    private Node adjustCard(boolean height) {
        if (!height) {
            VBox sides = new VBox(4, wallLeft, wallRight);
            HBox keys = new HBox(0, padWithName("Lugar", wallSpot), grow(), padWithName("Ajuste fino", wallNudge), grow(),
                    padWithName("Lado", sides));
            keys.setAlignment(Pos.TOP_CENTER);
            return section("Ajustar", null, keys, option("eye", "Contorno no item", null, wallLine));
        }
        GridPane turn = new GridPane();
        turn.setHgap(4);
        turn.setVgap(4);
        turn.addRow(0, ghostCcw, ghostCw);
        turn.addRow(1, ghostMirrorX, ghostMirrorY);
        HBox keys = new HBox(0, padWithName("Mover", pad), grow(), padWithName("Altura", heightPad), grow(), padWithName("Girar", turn));
        keys.setAlignment(Pos.TOP_CENTER);
        return section("Ajustar", ghostStatus, keys, option("eyeoff", "Esconder os originais", null, hideOriginals));
    }

    private Node[] ghostScreen() {
        (current == Screen.COPIAR ? modeCopy : modeMove).setSelected(true);
        return new Node[]{wide(segmented(modeMove, modeCopy)), selectionCard(false), adjustCard(true), tileSection()};
    }

    /** Lajota: which stack tile helps place furni (Mover, Preencher and presets use it). */
    private Node tileSection() {
        return section("Lajota", null, wide((Region) tileMenu.node()));
    }

    private Node[] wallScreen() {
        return new Node[]{selectionCard(false), adjustCard(false),
                section("Posição", null, row(wide(wallPos), wallPosCopy, wallPosPaste))};
    }

    private Node[] importScreen() {
        boolean ghostOn = ghost != null && ghost.active();
        presetList.setMaxWidth(Double.MAX_VALUE);
        VBox presetSec = section("Preset", typesMenu.node(), wide(presetSearch), row(wide(presetList), presetRefresh),
                preview, presetInfo);
        VBox where = section("Onde colocar", null, wide(segmented(presetClick, presetFit)),
                option("zap", "Colocar direto, sem fantasma", null, presetDirect));
        PresetConfig cfg = presets != null ? presets.loaded() : null;
        String plan = cfg == null ? null : cfg.getFloorPlan();
        if (plan != null && !plan.isEmpty()) {
            presetFloor.setText(plan);
            where.getChildren().add(option("lajota", "Piso do quarto", "Cole no editor de piso antes de colocar", presetFloorCopy));
        }
        java.util.List<Node> out = new java.util.ArrayList<>(java.util.List.of(presetSec, where));
        if (ghostOn) out.add(adjustCard(true));
        out.add(tileSection());
        out.add(row(wide(importGPresets)));
        return out.toArray(Node[]::new);
    }

    private Node[] fillScreen() {
        boolean ghostOn = ghost != null && ghost.active();
        fillPieceInfo.setWrapText(true);
        fillAreaInfo.setWrapText(true);
        java.util.List<Node> out = new java.util.ArrayList<>(java.util.List.of(
                section("Piso", null, row(wide(fillPieceInfo), fillPick)),
                section("Área", null, row(wide(fillAreaInfo), fillMark))));
        if (ghostOn) out.add(adjustCard(true));
        out.add(tileSection());
        return out.toArray(Node[]::new);
    }

    private void setupFill() {
        fillPieceInfo.setText("Nenhum piso escolhido");
        fillAreaInfo.setText("Nenhuma área marcada");
        fillPieceInfo.getStyleClass().add("gb-muted");
        fillAreaInfo.getStyleClass().add("gb-muted");
        fillPick.setTooltip(new Tooltip("Clique no piso, no quarto"));
        fillMark.setTooltip(new Tooltip("Clique em dois cantos do chão"));
        fillPick.setOnAction(e -> {
            if (picker == null) { log("Conecte o G-Build ao jogo primeiro."); return; }
            if (ghost != null && ghost.active()) ghost.cancel();
            tilePick.cancel();
            status("Clique no piso, no quarto.");
            picker.pickNext(id -> room.floor(id).ifPresent(f -> {
                FurniDataTools fd = presetHost == null ? null : presetHost.getFurniDataTools();
                String cls = fd == null || !fd.isReady() ? null : fd.getFloorItemName(f.typeId());
                if (cls == null) { status("Ainda carregando os dados dos mobis: tente de novo."); return; }
                fillPiece = f;
                fillCls = cls;
                if (ghost != null) ghost.blink(f.id());
                gbuild.ghost.Footprint fp = gbuild.ghost.Footprint.of(0, 0, f.rot(), sizes.dims(f.typeId()));
                int[] d = {fp.w(), fp.h()};
                Platform.runLater(() -> {
                    fillPieceInfo.setText(nameOf(cls) + " (" + d[0] + "x" + d[1] + ")");
                    status("Piso escolhido. Agora marque a área.");
                    refresh();
                });
            }));
        });
        fillMark.setOnAction(e -> {
            if (fillPiece == null) { status("Escolha o piso primeiro."); return; }
            if (picker == null) { log("Conecte o G-Build ao jogo primeiro."); return; }
            if (ghost != null && ghost.active()) ghost.cancel();
            status("Clique no primeiro canto, no chão do quarto.");
            awaitTile((x1, y1) -> {
                status("Agora o outro canto.");
                awaitTile((x2, y2) -> Platform.runLater(() -> showFill(x1, y1, x2, y2)));
            });
        });
    }

    /** The fill's ghost over the area between the two corners: the chosen floor, side by side, at its height. */
    private void showFill(int x1, int y1, int x2, int y2) {
        gbuild.room.FloorFurni f = fillPiece;
        String cls = fillCls;
        if (f == null || cls == null || presets == null) return;
        fillAreaInfo.setText((Math.abs(x2 - x1) + 1) + " x " + (Math.abs(y2 - y1) + 1) + " quadrados");
        java.util.List<int[]> roots = gbuild.fill.Fill.roots(room, f.typeId(), f.rot(), sizes.dims(f.typeId()), x1, y1, x2, y2);
        if (roots.isEmpty()) { log("Nenhum lugar livre nessa área para esse piso."); render(); return; }
        double z = Math.max(0, Math.round((f.z() - Math.max(0, room.floorLevel(f.x(), f.y()))) * 100) / 100.0);
        int mx = roots.stream().mapToInt(t -> t[0]).min().orElse(0), my = roots.stream().mapToInt(t -> t[1]).min().orElse(0);
        String why = presets.showConfig(gbuild.fill.Fill.preset(cls, f.rot(), z, roots), "Preencher " + nameOf(cls), mx, my);
        if (why != null) log(why);
        render();
    }

    private Node[] exportScreen() {
        java.util.List<Node> out = new java.util.ArrayList<>(java.util.List.of(selectionCard(true), exportPreview,
                section("Nome", null, presetName)));
        if (pickRoom.isSelected()) {
            floorCode.setText(room.floorCode());
            out.add(option("lajota", "Piso do quarto", "Vai junto no preset", floorCopy));
        }
        return out.toArray(Node[]::new);
    }

    /** The bar: Registro on the left on every screen, then Desfazer / Cancelar, and the main action filling the rest. */
    private Node[] actions() {
        java.util.List<Node> out = new java.util.ArrayList<>(java.util.List.of(notices.button()));
        if (settingsOpen) {
            int n = keyChanges();
            if (n > 0) {
                Label count = new Label(n + (n == 1 ? " mudança" : " mudanças"));
                count.getStyleClass().add("gb-muted");
                count.setMinWidth(Region.USE_PREF_SIZE);
                Button discard = gbuild.ui.Blocks.quiet(new Button("Descartar"));
                discard.setOnAction(e -> { keyDraft = keyMap.copy(); recording = null; render(); });
                out.addAll(java.util.List.of(count, discard, mainBtn));
            }
            return out.toArray(Node[]::new);
        }
        boolean ghostOn = ghost != null && ghost.active();
        switch (current) {
            case VISUAL, QUARTO -> {
                if (charView.trying()) {
                    Button back = gbuild.ui.Blocks.quiet(withIcon(new Button("Voltar ao meu"), "undo"));
                    back.setOnAction(e -> charView.backToMine());
                    out.addAll(java.util.List.of(back, mainBtn));
                }
            }
            case ACOES, EXTRAS -> { }
            case MOVER, COPIAR -> {
                out.add(undoBtn);
                if (ghostOn) out.add(ghostCancel);
                out.addAll(java.util.List.of(stop, mainBtn));
            }
            case PAREDE -> out.add(undoBtn);
            case APAGAR, EXPORTAR -> out.add(mainBtn);
            case IMPORTAR, PREENCHER -> {
                if (ghostOn) out.addAll(java.util.List.of(undoBtn, ghostCancel));
                out.addAll(java.util.List.of(stop, mainBtn));
            }
        }
        return out.toArray(Node[]::new);
    }

    /** What the main button says and does now. */
    private void updateMain() {
        String text = "", icon = "check";
        boolean enabled = true;
        Runnable run = () -> { };
        int f = selection.floorIds().size(), w = selection.wallIds().size();
        boolean on = ghost != null && ghost.active(), editing = on && ghost.block() != null, busy = running();
        if (settingsOpen) { text = "Salvar alterações"; run = this::saveKeys; }
        else switch (current) {
            case VISUAL, QUARTO -> { text = charView.wearLabel(); icon = "shirt"; run = charView::wearShown; }
            case MOVER, COPIAR -> {
                boolean move = current == Screen.MOVER;
                if (editing) {
                    text = (move ? "Alocar " : "Colocar ") + mobis(ghost.block().pieces().size());
                    run = () -> { selectionOff(); ghostDo(move ? () -> ghost.allocate() : this::startCopy); };
                    enabled = !busy;
                } else if (f == 0) { text = "Escolha os mobis"; icon = "mobi"; enabled = false; }
                else {
                    text = "Confirmar " + mobis(f);
                    run = () -> { selectionOff(); tilePick.cancel(); ghostDo(() -> ghost.confirm()); };
                    enabled = ghost != null && !on;
                }
            }
            case APAGAR -> {
                int n = f + w;
                icon = "inventory";
                run = this::deleteSelected;
                if (n == 0) { text = "Escolha os mobis"; icon = "mobi"; enabled = false; }
                else text = deleteArmed > 0 ? "Clique de novo: recolher " + n : "Recolher " + mobis(n);
            }
            case PREENCHER -> {
                if (editing) { text = "Colocar " + mobis(ghost.block().pieces().size()); run = () -> ghostDo(this::placePreset); enabled = !busy; }
                else if (fillPiece == null) { text = "Escolha o piso"; icon = "mobi"; enabled = false; }
                else { text = "Marque a área"; icon = "area"; enabled = false; }
            }
            case IMPORTAR -> {
                boolean loaded = presets != null && presets.loaded() != null;
                if (editing) { text = "Colocar preset"; run = () -> ghostDo(this::placePreset); enabled = !busy; }
                else if (!loaded) { text = "Escolha um preset"; icon = "package"; enabled = false; }
                else {
                    boolean direct = presetDirect.isSelected();
                    text = direct ? "Colocar preset" : "Mostrar no quarto";
                    icon = direct ? "check" : "ghost";
                    run = () -> showPresetGhost(presetClick.isSelected());
                    enabled = !busy && (presetClick.isSelected() || presets.hasOrigin());
                }
            }
            case EXPORTAR -> {
                icon = "save";
                run = this::savePreset;
                if (f == 0) { text = "Escolha os mobis"; icon = "mobi"; enabled = false; }
                else { text = "Salvar preset"; enabled = !busy; }
            }
            default -> { }
        }
        mainBtn.setText(text);
        mainBtn.setGraphic(Icons.of(icon, 18));
        boolean ready = enabled && mainBtn.isDisabled() && actionBar.getChildren().contains(mainBtn);
        mainBtn.setDisable(!enabled);
        if (ready) gbuild.ui.Motion.glow(mainBtn);
        mainRun = run;
        boolean stops = busy && !settingsOpen && (current == Screen.MOVER || current == Screen.COPIAR || current.placesPreset());
        mainBtn.setVisible(!stops);
        mainBtn.setManaged(!stops);
        stop.setVisible(stops);
        stop.setManaged(stops);
    }

    /** Importar: shows the preset's ghost where clicked or where it was saved; with Colocar direto it goes at once. */
    private void showPresetGhost(boolean click) {
        if (presets == null || presets.loaded() == null) { log(PresetsController.NOTHING_LOADED); return; }
        selectionOff();
        if (!click) { presetAt(() -> presets.fit()); return; }
        status("Clique no chão do quarto.");
        awaitTile((x, y) -> Platform.runLater(() -> presetAt(() -> presets.showAt(x, y))));
    }

    private void savePreset() {
        selectionOff();
        if (presets == null) { log("Conecte o G-Build ao jogo primeiro."); return; }
        String plan = pickRoom.isSelected() ? room.floorCode() : null;
        String why = presets.save(selection.floorIds(), presetName.getText(), plan, msg -> Platform.runLater(() -> {
            log(msg);
            if (msg.startsWith("Preset salvo")) { presetName.clear(); refreshPresetList(); }
        }));
        if (why != null) log(why); else status("Salvando (lendo os wireds)...");
    }

    /** The maquete of the chosen floor furni, as Salvar preset would keep them. */
    private void updateExportPreview() {
        Set<Integer> ids = selection.floorIds();
        String sig = ids + "/" + room.floor().size() + "/" + (classOf(0) != null || presetHost != null);
        if (sig.equals(exportShown)) return;
        exportShown = sig;
        java.util.List<gbuild.room.FloorFurni> list = ids.stream().map(room::floor).flatMap(java.util.Optional::stream).toList();
        if (list.isEmpty()) { exportPreview.clear("Escolha os mobis para ver o preset"); return; }
        int minX = list.stream().mapToInt(gbuild.room.FloorFurni::x).min().orElse(0);
        int minY = list.stream().mapToInt(gbuild.room.FloorFurni::y).min().orElse(0);
        double minZ = list.stream().mapToDouble(gbuild.room.FloorFurni::z).min().orElse(0);
        org.json.JSONArray furni = new org.json.JSONArray();
        java.util.Set<String> classes = new java.util.HashSet<>();
        for (gbuild.room.FloorFurni f : list) {
            String cls = classOf(f.typeId());
            if (cls == null) continue;
            classes.add(cls);
            furni.put(new org.json.JSONObject().put("id", f.id()).put("className", cls).put("name", cls).put("rotation", f.rot())
                    .put("location", new org.json.JSONObject().put("x", f.x() - minX).put("y", f.y() - minY).put("z", f.z() - minZ)));
        }
        if (furni.isEmpty()) { exportPreview.clear("Carregando os dados dos mobis..."); exportShown = ""; return; }
        org.json.JSONObject wired = new org.json.JSONObject().put("conditions", new org.json.JSONArray())
                .put("effects", new org.json.JSONArray()).put("triggers", new org.json.JSONArray());
        try {
            PresetConfig cfg = new PresetConfig(new org.json.JSONObject().put("furni", furni).put("wired", wired).put("bindings", new org.json.JSONArray()));
            exportPreview.show(cfg, presets != null ? presets::dims : c -> new int[]{1, 1});
            visuals.prefetch(classes);
        } catch (RuntimeException ex) {
            exportPreview.clear("Não deu para mostrar a maquete");
        }
    }

    private Node[] settingsScreen() {
        return new Node[]{
                section("De onde vêm os mobis", null, sourceGrid(),
                        option("alert", "Colocar mesmo se faltar mobi", null, copyIncomplete)),
                entradaNode(),
                section("Aparência", null, option("sparkle", "Animações", null, animations)),
                section("Sobre", null, muted("Habbo Companion " + GBuild.class.getAnnotation(ExtensionInfo.class).Version()
                        + " · reúne o G-BuildTools e o G-Presets. Feito por fãs, sem ligação com a Sulake."))};
    }

    /** How many shortcuts differ between the editing copy and the saved keys. */
    private int keyChanges() {
        int n = 0;
        for (gbuild.keys.KeyMap.Action a : gbuild.keys.KeyMap.Action.values())
            if (!java.util.Objects.equals(keyDraft.key(a), keyMap.key(a))) n++;
        return n;
    }

    private void saveKeys() {
        keyMap = keyDraft.copy();
        saveSetting("keys", keyMap.save());
        recording = null;
        status("Atalhos salvos.");
        render();
    }

    /** Entrada: folded by default; open, every shortcut with its key (click it, then press the new key). */
    private Node entradaNode() {
        int changed = keyDraft.changed();
        Label t = new Label("ENTRADA");
        t.getStyleClass().add("gb-card-title");
        Label s = new Label(gbuild.keys.KeyMap.Action.values().length + " atalhos de teclado"
                + (changed > 0 ? " · " + changed + (changed == 1 ? " mudado" : " mudados") : ""));
        s.getStyleClass().add("gb-muted");
        VBox text = new VBox(1, t, s);
        HBox face = new HBox(12, Icons.of("keyboard", 18), text, grow(), Icons.of(entradaOpen ? "chev" : "chevr", 18));
        face.setAlignment(Pos.CENTER_LEFT);
        Button acc = new Button();
        acc.setGraphic(face);
        acc.getStyleClass().add("gb-acc");
        acc.setMaxWidth(Double.MAX_VALUE);
        face.prefWidthProperty().bind(acc.widthProperty().subtract(26));
        acc.setOnAction(e -> { entradaOpen = !entradaOpen; recording = null; render(); });
        if (!entradaOpen) return acc;
        VBox list = new VBox();
        for (gbuild.keys.KeyMap.Action a : gbuild.keys.KeyMap.Action.values()) {
            Label name = new Label(a.label);
            name.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(name, Priority.ALWAYS);
            Label mark = new Label("mudou");
            mark.getStyleClass().add("gb-key-changed");
            boolean diff = !java.util.Objects.equals(keyDraft.key(a), a.usual());
            mark.setVisible(diff);
            mark.setManaged(diff);
            Button cap = new Button(recording == a ? "Aperte uma tecla…" : gbuild.keys.KeyMap.label(keyDraft.key(a)));
            cap.getStyleClass().add("gb-key-cap");
            if (recording == a) cap.getStyleClass().add("gb-recording");
            cap.setTooltip(new Tooltip("Clique e aperte a nova tecla. Esc cancela, Delete tira o atalho"));
            cap.setOnAction(e -> { recording = recording == a ? null : a; render(); });
            HBox r = new HBox(12, name, mark, cap);
            r.setAlignment(Pos.CENTER_LEFT);
            r.getStyleClass().add("gb-key-row");
            if (list.getChildren().isEmpty()) r.setStyle("-fx-border-color: transparent;");
            list.getChildren().add(r);
        }
        Button restore = gbuild.ui.Blocks.quiet(withIcon(new Button("Restaurar padrão"), "refresh"));
        restore.setOnAction(e -> { keyDraft.reset(); recording = null; render(); });
        VBox box = new VBox(list, row(muted("NumPad 1–9 movem o fantasma."), grow(), restore));
        box.getStyleClass().add("gb-box");
        return new VBox(8, acc, box);
    }

    // ---------------------------------------------------------------- wiring

    private void setupShared() {
        clear.setOnAction(e -> {
            selectionOff();
            tilePick.cancel();
            if (screen != null) screen.clearSelection(); else selection.clear();
            if (pickRoom.isSelected()) pickMobis.setSelected(true);
        });
        clear.setTooltip(new Tooltip("Limpar a seleção"));
        pickMobis.setTooltip(new Tooltip("Clique de novo para ligar: depois clique nos mobis no jogo"));
        pickArea.setTooltip(new Tooltip("Clique de novo para ligar: depois clique em dois cantos do chão"));
        pickRoom.setTooltip(new Tooltip("Todos os mobis de chão, com o piso"));
        pickWall.setTooltip(new Tooltip("Clique para ligar: depois clique nos mobis de parede no jogo"));
        pickWall.setSelected(true);
        wallJoin.setTooltip(new Tooltip("Junta os escolhidos lado a lado na parede, sem um ficar por cima do outro"));
        wallJoin.setOnAction(e -> {
            selectionOff();
            if (walls == null) { log("Conecte o G-Build ao jogo primeiro."); return; }
            java.util.Map<Integer, int[]> edges = wallEdges(selection.wallIds());
            if (edges == null) { log("Lendo o tamanho dos mobis de parede... clique em Juntar de novo em instantes."); return; }
            report(walls.lineUp(selection.wallIds(), edges::get, 2));
            Platform.runLater(this::refresh);
        });
        (setting("pickBy", "MOBIS").equals("AREA") ? pickArea : pickMobis).setSelected(true);
        pickBy.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null || was == null) return;    // a click on the chosen mode: armSeg handles it
            arm(false, false);
            if (now == pickRoom) selectWholeRoom();
            else {
                saveSetting("pickBy", now == pickArea ? "AREA" : "MOBIS");
                if (was == pickRoom && screen != null) screen.clearSelection();
            }
            render();
        });
        roomInfo.getStyleClass().add("gb-muted");
        wallLeft.setTooltip(new Tooltip("Parede da esquerda"));
        wallRight.setTooltip(new Tooltip("Parede da direita"));
        keepSel.setSelected(Boolean.parseBoolean(setting("keepSel", "false")));
        keepSel.setOnAction(e -> {
            saveSetting("keepSel", keepSel.isSelected());
            if (ghost != null) ghost.setKeepSelection(keepSel.isSelected());
            status(keepSel.isSelected() ? "Seleção mantida depois de Alocar." : "A seleção sai depois de Alocar.");
        });
        wallLeft.setOnAction(e -> { wallLeft.setSelected(true); onWallSide(true); });
        wallRight.setOnAction(e -> { wallRight.setSelected(true); onWallSide(false); });
        ghostStatus.getStyleClass().add("gb-ghost-text");
        ghostStatus.setWrapText(true);
        ghostCcw.setOnAction(e -> ghostDo(() -> { ghost.rotate(false); return null; }));
        ghostCw.setOnAction(e -> ghostDo(() -> { ghost.rotate(true); return null; }));
        ghostMirrorX.setOnAction(e -> ghostDo(() -> { ghost.mirror(true); return null; }));
        ghostMirrorY.setOnAction(e -> ghostDo(() -> { ghost.mirror(false); return null; }));
        typeFilter.addListener(() -> Platform.runLater(this::typesChanged));
        wallPos.setPromptText("Escolha um mobi de parede");
        wallPos.getStyleClass().add("gb-mono");
        wallPos.setTooltip(new Tooltip("Posição do mobi escolhido. Edite e aperte Enter para levar os escolhidos para lá"));
        wallPos.setOnAction(e -> moveWallsTo(wallPos.getText()));
        // copying a position lets go of that furni, so the next one clicked can take the same spot
        wallPosCopy.setOnAction(e -> {
            String t = wallPos.getText();
            if (gbuild.room.WallLocation.tryParse(t) == null) { log("Escolha um mobi de parede para copiar a posição."); return; }
            javafx.scene.input.ClipboardContent c = new javafx.scene.input.ClipboardContent();
            c.putString(t.trim());
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(c);
            int id = walls == null ? -1 : walls.shownId(selection.wallIds());
            if (id >= 0 && !keepSel.isSelected()) {
                Set<Integer> rest = new java.util.HashSet<>(selection.wallIds());
                rest.remove(id);
                selection.set(selection.floorIds(), rest);
            }
            status("Posição copiada: " + t.trim() + (id >= 0 ? ". Agora clique no outro mobi e cole." : ""));
            Platform.runLater(this::refresh);
        });
        wallPosPaste.setOnAction(e -> {
            String t = javafx.scene.input.Clipboard.getSystemClipboard().getString();
            if (gbuild.room.WallLocation.tryParse(t) == null) { log("Não há uma posição de parede copiada."); return; }
            moveWallsTo(t);
        });
        modeMove.setTooltip(new Tooltip("Os mobis escolhidos mudam de lugar"));
        modeCopy.setTooltip(new Tooltip("Cria cópias: os originais ficam"));
        for (ToggleButton m : new ToggleButton[]{modeMove, modeCopy}) {
            Screen to = m == modeMove ? Screen.MOVER : Screen.COPIAR;
            m.setOnAction(e -> { if (!m.isSelected()) m.setSelected(true); else if (current != to) show(to); });
        }
        hideOriginals.setOnAction(e -> ghostDo(() -> {
            ghost.setView(hideOriginals.isSelected() ? GhostController.View.GHOST : GhostController.View.BOTH);
            return null;
        }));
        wallLine.setSelected(Boolean.parseBoolean(setting("wallLine", "true")));
        wallLine.setOnAction(e -> {
            saveSetting("wallLine", wallLine.isSelected());
            if (look != null) look.setWallOutline(wallLine.isSelected());
        });
        ghostLine = row(Icons.of("ghost", 14), ghostStatus);
        ghostLine.getStyleClass().add("gb-ghost-line");
        undoCount.getStyleClass().setAll("label", "gb-undo-count");
        HBox undoBox = new HBox(6, Icons.of("undo", 18), undoCount);
        undoBox.setAlignment(Pos.CENTER_LEFT);
        undoBtn.setGraphic(undoBox);
        undoBtn.getStyleClass().add("gb-quiet");
        undoBtn.setTooltip(new Tooltip("Desfazer a última ação (até 10)"));
        undoBtn.setOnAction(e -> undo());
        stop.setTooltip(new Tooltip("Para de colocar; o que já foi fica"));
        stop.setOnAction(e -> { if (copyRunner != null) copyRunner.stop(); });
        stop.getStyleClass().addAll("gb-danger", "gb-main");
        stop.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(stop, Priority.ALWAYS);
    }

    private void setupGhostScreens() {
        ghostCancel.setTooltip(new Tooltip("Tira o fantasma"));
        ghostCancel.setOnAction(e -> ghostDo(() -> { ghost.cancel(); return null; }));
    }

    /** First click asks, the second (within 4 s) picks the chosen furni up to the inventory. */
    private void deleteSelected() {
        selectionOff();
        if (engine == null) { log("Conecte o G-Build ao jogo primeiro."); return; }
        java.util.List<Integer> floor = new java.util.ArrayList<>(selection.floorIds()), wall = new java.util.ArrayList<>(selection.wallIds());
        int n = floor.size() + wall.size();
        if (n == 0) { status("Escolha os mobis primeiro."); return; }
        long now = System.currentTimeMillis();
        if (now - deleteArmed > 4000) {
            deleteArmed = now;
            updateMain();
            status("Clique de novo para recolher ao inventário.");
            javafx.animation.PauseTransition back = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(4));
            back.setOnFinished(x -> { if (deleteArmed == now) disarmDelete(); });
            back.play();
            return;
        }
        disarmDelete();
        if (screen != null) screen.clearSelection(); else selection.clear();
        status("Recolhendo " + n + (n == 1 ? " mobi..." : " mobis..."));
        engine.submitPickups(floor, wall, () -> Platform.runLater(() ->
                log(n + (n == 1 ? " mobi foi" : " mobis foram") + " para o inventário.")));
    }

    private void disarmDelete() {
        deleteArmed = 0;
        updateMain();
    }

    private void setupImport() {
        presetList.setPromptText("Escolha um preset");
        presetList.setOnAction(e -> { if (!filteringPresets) loadPreset(presetList.getValue()); });
        presetSearch.setPromptText("Pesquisar preset pelo nome");
        presetSearch.textProperty().addListener((o, a, b) -> filterPresets());
        presetSearch.setOnAction(e -> {                    // Enter: one left is chosen, else the list opens
            if (presetList.getItems().size() == 1) {
                presetList.setValue(presetList.getItems().get(0));
                loadPreset(presetList.getValue());
            } else if (!presetList.getItems().isEmpty()) presetList.show();
        });
        presetSearch.setOnKeyPressed(e -> { if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE && !presetSearch.getText().isEmpty()) { presetSearch.clear(); e.consume(); } });
        presetRefresh.setOnAction(e -> refreshPresetList());
        presetInfo.getStyleClass().add("gb-muted");
        presetClick.setTooltip(new Tooltip("Depois clique no chão do quarto"));
        presetFit.setTooltip(new Tooltip("Onde estava ao ser exportado"));
        presetDirect.setSelected(Boolean.parseBoolean(setting("presetDirect", "false")));
        presetDirect.setOnAction(e -> { saveSetting("presetDirect", presetDirect.isSelected()); updateMain(); });
        presetClick.setSelected(true);
        presetWhere.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) was.setSelected(true);
            updateMain();
        });
        refreshPresetList();
    }

    private void setupExport() {
        presetName.setPromptText("Ex.: Banheiro moderno");
        presetName.setOnAction(e -> { if (!mainBtn.isDisabled()) mainRun.run(); });
    }

    /** Quarto: every floor furni is selected, and the preset keeps the room's floor. */
    private void selectWholeRoom() {
        Set<Integer> ids = typeFilter.keep(room.floor(), this::classOf);
        selection.set(ids, Set.of());
        int out = room.floor().size() - ids.size();
        status("Quarto: " + ids.size() + " mobis" + (out > 0 ? " (" + out + " de fora)." : "."));
    }

    // ---------------------------------------------------------------- deixar de fora (tipos)

    private String classOf(int typeId) {
        FurniDataTools fd = presetHost == null ? null : presetHost.getFurniDataTools();
        return fd == null || !fd.isReady() ? null : fd.getFloorItemName(typeId);
    }

    /** The name players see; the class when the furnidata has none. */
    private String nameOf(String cls) {
        FurniDataTools fd = presetHost == null ? null : presetHost.getFurniDataTools();
        furnidata.details.FloorItemDetails d = fd == null || !fd.isReady() || cls == null ? null : fd.getFloorItemDetails(cls);
        return d != null && d.name != null && !d.name.isBlank() ? d.name.trim() : cls;
    }

    private Set<Integer> withoutExcluded(Set<Integer> ids) {
        if (typeFilter.isEmpty()) return ids;
        java.util.List<gbuild.room.FloorFurni> furni = ids.stream().map(room::floor).flatMap(java.util.Optional::stream).toList();
        return typeFilter.keep(furni, this::classOf);
    }

    /** The types the list offers: the preset's in Importar, the room's elsewhere. */
    private java.util.List<gbuild.ui.TypesMenu.Entry> typeEntries() {
        java.util.Map<String, Integer> n = new java.util.LinkedHashMap<>();
        if (current == Screen.IMPORTAR) {
            PresetConfig cfg = shownPreset;
            if (cfg != null) cfg.getFurniture().forEach(f -> n.merge(f.getClassName(), 1, Integer::sum));
        } else {
            for (gbuild.room.FloorFurni f : room.floor()) { String c = classOf(f.typeId()); if (c != null) n.merge(c, 1, Integer::sum); }
        }
        visuals.prefetch(n.keySet());
        java.util.List<gbuild.ui.TypesMenu.Entry> out = new java.util.ArrayList<>();
        n.forEach((c, k) -> out.add(new gbuild.ui.TypesMenu.Entry(c, nameOf(c), k)));
        return out;
    }

    /** A type was left out or brought back: saved, taken out of the selection, the maquete redrawn. */
    private void typesChanged() {
        saveSetting("exclude", typeFilter.save());
        Set<Integer> floor = selection.floorIds(), kept = withoutExcluded(floor);
        if (kept.size() != floor.size()) {
            selection.set(kept, selection.wallIds());
            log((floor.size() - kept.size()) + " mobis saíram da seleção (tipo deixado de fora).");
        }
        if (current == Screen.IMPORTAR && presetList.getValue() != null) {
            loadPreset(presetList.getValue());
            if (ghost != null && ghost.active()) log("O fantasma já mostrado não muda: mostre-o de novo para deixar o tipo de fora.");
        }
        refresh();
    }

    private void setupSettings() {
        for (int i = 0; i < SOURCES.length; i++) {
            int index = i;
            HBox icons = new HBox(4);
            icons.setAlignment(Pos.CENTER_LEFT);
            icons.getChildren().add(Icons.of(SOURCE_ICONS[i][0], 18));
            if (SOURCE_ICONS[i].length > 1) {
                Label plus = new Label("+");
                plus.getStyleClass().add("gb-source-plus");
                Node second = Icons.of(SOURCE_ICONS[i][1], 14);
                second.setOpacity(0.6);
                icons.getChildren().addAll(plus, second);
            }
            Label name = new Label(SOURCE_LABELS[i]);
            name.getStyleClass().add("gb-source-name");
            Label hint = new Label(SOURCE_HINTS[i]);
            hint.getStyleClass().add("gb-source-hint");
            VBox v = new VBox(3, icons, name, hint);
            ToggleButton t = new ToggleButton();
            t.setGraphic(v);
            t.setToggleGroup(sourceGroup);
            t.getStyleClass().add("gb-source");
            t.setMaxWidth(Double.MAX_VALUE);
            t.setMinHeight(Region.USE_PREF_SIZE);
            t.setAlignment(Pos.TOP_LEFT);
            t.setOnAction(e -> {
                if (!t.isSelected()) t.setSelected(true);
                saveSetting("copySource", SOURCES[index].name());
            });
            sourceOptions[i] = t;
        }
        sourceOptions[sourceIndex(setting("copySource", ""))].setSelected(true);
        copyIncomplete.setSelected(Boolean.parseBoolean(setting("copyIncomplete", "false")));
        copyIncomplete.setOnAction(e -> saveSetting("copyIncomplete", copyIncomplete.isSelected()));
        // the app's own switch: it wins over the Windows animation setting either way
        animations.setSelected(Boolean.parseBoolean(setting("animations", "true")));
        gbuild.ui.Motion.setOn(animations.isSelected());
        animations.setOnAction(e -> { gbuild.ui.Motion.setOn(animations.isSelected()); saveSetting("animations", animations.isSelected()); });
        importGPresets.setOnAction(e -> importFromGPresets());

        int tile = Integer.parseInt(setting("tile", "0"));
        tileMenu.select(tile == 1 ? 0 : Math.max(0, Math.min(tile, gbuild.ui.TileMenu.OPTIONS.size() - 1)));
        tileMenu.selectSteps(Integer.parseInt(setting("steps", "0")) == 1 ? 1 : 0);
    }

    /** The shortcuts from Configurações › Entrada; NumPad 1–9 always move. Typing in a field is left alone. */
    private void setupKeys() {
        root.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            String k = e.getCode().getName();          // "Numpad 7", "Enter", "Z"
            if (recording != null) {
                e.consume();
                if (e.getCode().isModifierKey()) return;
                if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) recording = null;
                else {
                    keyDraft.set(recording, e.getCode() == javafx.scene.input.KeyCode.DELETE ? null
                            : new gbuild.keys.KeyMap.Key(k, e.isShortcutDown(), e.isShiftDown(), e.isAltDown()));
                    recording = null;
                }
                render();
            }
        });
        root.setOnKeyPressed(this::shortcut);
    }

    private void shortcut(javafx.scene.input.KeyEvent e) {
        {
            if (e.isConsumed() || e.getTarget() instanceof javafx.scene.control.TextInputControl || settingsOpen) return;
            String k = e.getCode().getName();
            gbuild.keys.KeyMap.Action a = keyMap.action(k, e.isShortcutDown(), e.isShiftDown(), e.isAltDown());
            if (a != null) {
                switch (a) {
                    case MAIN -> { if (!mainBtn.isDisabled() && mainBtn.isVisible() && actionBar.getChildren().contains(mainBtn)) mainRun.run(); }
                    case UNDO -> undo();
                    case UP -> { heightPad.flash(true); onHeight(heightPad.hundredths()); }
                    case DOWN -> { heightPad.flash(false); onHeight(-heightPad.hundredths()); }
                    case TURN -> { if (ghost != null && ghost.active()) ghostDo(() -> { ghost.rotate(true); return null; }); }
                    case HIDE -> { if (!hideOriginals.isDisabled()) hideOriginals.fire(); }
                    case STEP -> pad.cycleStep();
                }
                e.consume();
            } else if (k.startsWith("Numpad ")) {
                Direction d = Direction.fromNumpad(k.charAt(k.length() - 1) - '0');
                if (d != null) { if (current != Screen.PAREDE) pad.flash(d); onMove(d, pad.step()); e.consume(); }
            }
        }
    }

    /** Enter: the main action of the screen. */
    private void primary() {
        switch (current) {
            case MOVER -> ghostDo(() -> ghost.allocate());
            case COPIAR -> ghostDo(this::startCopy);
            case IMPORTAR, PREENCHER -> ghostDo(this::placePreset);
            default -> { }
        }
    }

    private void undo() {
        if (current == Screen.PAREDE) { if (walls != null) report(walls.undo()); refresh(); }
        else ghostDo(() -> ghost.undo());
    }

    // ---------------------------------------------------------------- extension

    @Override
    public void initExtension() {
        RoomPacketBinder.bind(this, room, items, this::log);

        look = new SelectionHighlighter(selection, this::sendToClient);
        look.setWallOutline(wallLine.isSelected());
        look.setEnabled(true);
        // the test channel: development only. The installed app runs as administrator and takes no orders from a file.
        if (System.getProperty("gbuild.home") == null) DebugCommands.watch(appDir().resolve("G-Build-cmd.txt"), this::debugCommand);
        sniffer = new gbuild.selection.PacketSniffer(appDir().resolve("G-Build-sniff.log"));
        intercept(HMessage.Direction.TOSERVER, m -> sniffer.record(true, m.getPacket().headerId(), m.getPacket().toBytes()));
        intercept(HMessage.Direction.TOCLIENT, m -> sniffer.record(false, m.getPacket().headerId(), m.getPacket().toBytes()));

        picker = new InGameSelector(this, selection, id -> room.floor(id).isPresent(), id -> room.wall(id).isPresent());
        picker.setLog(this::log);
        pickKinds();
        engine = new MoveEngine(
                (name, args) -> sendToServer(new HPacket(name, HMessage.Direction.TOSERVER, args.toArray())),
                ms -> { try { Thread.sleep(ms); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); } },
                java.util.concurrent.Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "gbuild-moves"); t.setDaemon(true); return t; }));
        picker.setOwnMove(engine::isOwnMove);
        engine.setOnIdle(() -> { sleepQuietly(350); look.refresh(); });   // the game drops the outline of moved furni
        walls = new WallMover(room, engine);
        hider = new gbuild.selection.Hider(this::sendToClient);
        hider.addListener(() -> Platform.runLater(() -> {
            int n = hider.count();
            if (n > 0 && !showHidden.isVisible()) { showHidden.setVisible(true); gbuild.ui.Motion.popIn(showHidden); }
            else if (n == 0 && showHidden.isVisible()) gbuild.ui.Motion.popOut(showHidden, () -> showHidden.setVisible(hider.count() > 0));
            showHidden.setTooltip(new Tooltip(n == 1 ? "Mostrar o mobi escondido" : "Mostrar os " + n + " mobis escondidos"));
        }));
        ghost = new GhostController(room, items, selection, engine, this::sendToClient, this::log,
                (ms, r) -> { Thread t = new Thread(() -> { sleepQuietly(ms); r.run(); }, "gbuild-ghost"); t.setDaemon(true); t.start(); },
                () -> look.refresh());
        ghost.addListener(() -> Platform.runLater(this::onGhostChange));
        ghost.setKeepSelection(keepSel.isSelected());
        ghost.setMode(current == Screen.COPIAR ? GhostMode.COPY : GhostMode.MOVE);
        ghost.setTurns(visuals.turns());
        int savedTile = Integer.parseInt(setting("tile", "0"));
        if (savedTile >= 2 && savedTile < gbuild.ui.TileMenu.OPTIONS.size()) ghost.setTileType(gbuild.ui.TileMenu.OPTIONS.get(savedTile).typeId());
        ghost.setFollowFloor(Integer.parseInt(setting("steps", "0")) == 1);
        presetHost = new gbuild.copy.GBuildPresetHost(this, this::log, () -> ghost, items::get);
        copyRunner = new gbuild.copy.CopyRunner(presetHost, presetHost.getExporter(), new GPresetImporter(presetHost), room);
        copyRunner.setHiddenAreas(this::hiddenAreas);
        copyRunner.setDims(t -> sizes.dims(t));
        copyRunner.setOnEnd(() -> Platform.runLater(() -> {
            if (keepSel.isSelected() && current == Screen.COPIAR && ghost != null && !ghost.active() && !selection.floorIds().isEmpty())
                report(ghost.confirm());
            refresh();
        }));
        presets = new PresetsController(ghost, room, presetHost, copyRunner, this::log);
        presets.setExcluded(typeFilter::excluded);
        screen = new ScreenEffects(ghost, look, selection, () -> { picker.cancelPick(); tilePick.cancel(); });
        // the JVM may be stopped without the window closing first: best effort to leave the room clean
        Runtime.getRuntime().addShutdownHook(new Thread(() -> { try { screen.removeAll(); } catch (RuntimeException ignored) { } }));
        picker.setIgnore(GhostController::isGhost);
        picker.setLocked(ghost::active);
        // nothing the client says about a ghost may reach the server; a move/turn of a ghost moves the whole block
        for (String name : gbuild.ghost.GhostGuard.GUARDED)
            intercept(HMessage.Direction.TOSERVER, name, m -> { if (gbuild.ghost.GhostGuard.aboutGhost(name, m.getPacket())) m.setBlocked(true); });
        intercept(HMessage.Direction.TOSERVER, "MoveObject", m -> {
            HPacket p = m.getPacket();
            try {
                int id = p.readInteger();
                if (!GhostController.isGhost(id)) return;
                m.setBlocked(true);
                int x = p.readInteger(), y = p.readInteger(), dir = p.readInteger();
                ghost.onClientMove(id, x, y, dir);
            } catch (RuntimeException ignored) {
            } finally { p.resetReadIndex(); }
        });
        // a clicked floor tile (preset spot, area corner): the walk is taken and blocked
        intercept(HMessage.Direction.TOSERVER, "MoveAvatar", m -> {
            HPacket p = m.getPacket();
            try {
                if (tilePick.waiting() && tilePick.offer(p.readInteger(), p.readInteger())) {
                    m.setBlocked(true);
                    picker.cancelPick();
                }
            } catch (RuntimeException ignored) {
            } finally { p.resetReadIndex(); }
        });
        intercept(HMessage.Direction.TOCLIENT, "RoomReady", m -> {
            ghost.roomChanged(); walls.forget(); tilePick.cancel(); hider.forget();
            HPacket p = m.getPacket();
            try { p.readString(); roomId = p.readInteger(); } catch (RuntimeException ignored) { } finally { p.resetReadIndex(); }
            Platform.runLater(this::refresh);
        });
        // corner profile: who is playing (asked once below, as the client does at login) and the room's name
        intercept(HMessage.Direction.TOCLIENT, "UserObject", m -> {
            gbuild.profile.Profile.User u = gbuild.profile.Profile.user(m.getPacket());
            if (u != null) Platform.runLater(() -> {
                onLogin.accept(u.name());
                userName.setText(u.name());
                if (u.figure() != null && !u.figure().isEmpty()) showHead(u.figure());
            });
        });
        // Personagem: who I am and who is in the room, from the game's own packets
        intercept(HMessage.Direction.TOCLIENT, "UserObject", m -> gbuild.character.CharacterPackets.userObject(m.getPacket(), people));
        intercept(HMessage.Direction.TOCLIENT, "FigureUpdate", m -> gbuild.character.CharacterPackets.figureUpdate(m.getPacket(), people));
        intercept(HMessage.Direction.TOCLIENT, "Users", m -> gbuild.character.CharacterPackets.users(m.getPacket(), people));
        intercept(HMessage.Direction.TOCLIENT, "UserChange", m -> gbuild.character.CharacterPackets.userChange(m.getPacket(), people));
        intercept(HMessage.Direction.TOCLIENT, "UserRemove", m -> gbuild.character.CharacterPackets.userRemove(m.getPacket(), people));
        intercept(HMessage.Direction.TOCLIENT, "RoomReady", m -> people.roomChanged());
        // Personagem › Extras: every packet by its short name ("Chat", "LookTo"), whatever the hotel's list calls it
        intercept(HMessage.Direction.TOSERVER, m -> {
            String name = shortName(HMessage.Direction.TOSERVER, m.getPacket().headerId());
            if (name == null) return;
            if (extras.blockOutgoing(name, System.currentTimeMillis())) { m.setBlocked(true); return; }
            if (name.equals("Dance")) {
                HPacket p = m.getPacket();
                try { extras.danced(p.readInteger()); } catch (RuntimeException ignored) { } finally { p.resetReadIndex(); }
            }
        });
        intercept(HMessage.Direction.TOCLIENT, m -> {
            String name = shortName(HMessage.Direction.TOCLIENT, m.getPacket().headerId());
            if (name == null) return;
            HPacket p = m.getPacket();
            switch (name) {
                case "Chat", "Shout", "Whisper", "UserTyping" -> {
                    try { if (extras.blockChat(p.readInteger(), people.myIndex())) m.setBlocked(true); }
                    catch (RuntimeException ignored) { } finally { p.resetReadIndex(); }
                }
                case "RoomReady" -> {
                    String note = extras.roomEntered(System.currentTimeMillis());
                    if (note != null) Platform.runLater(() -> { log(note); if (current == Screen.EXTRAS) render(); });
                    int dance = extras.danceToKeep();
                    if (dance > 0) later(3000, () -> sendNamed(true, "Dance", dance));
                }
                case "Users" -> {
                    try {
                        int me = people.myIndex();
                        java.util.List<String> names = new java.util.ArrayList<>();
                        for (gearth.extensions.parsers.HEntity e : gearth.extensions.parsers.HEntity.parse(p))
                            if (e.getEntityType() == gearth.extensions.parsers.HEntityType.HABBO && e.getIndex() != me) names.add(e.getName());
                        String note = extras.entered(names, System.currentTimeMillis());
                        if (note != null) Platform.runLater(() -> notices.say(note));
                    } catch (RuntimeException ignored) {
                    } finally { p.resetReadIndex(); }
                }
                default -> { }
            }
        });
        intercept(HMessage.Direction.TOCLIENT, "GetGuestRoomResult", m -> {
            gbuild.profile.Profile.Room r = gbuild.profile.Profile.room(m.getPacket());
            if (r != null) { roomNames.put(r.id(), r.name()); Platform.runLater(this::refresh); }
        });
        onConnect((host, port, hotelVersion, clientIdentifier, clientType) -> {
            hotelHost = host;
            shortNames.clear();
            sendToServer(new HPacket("InfoRetrieve", HMessage.Direction.TOSERVER));
            FurniDataTools furniData = new FurniDataTools(host, () -> {
                log("Dados dos mobis carregados.");
                visuals.prefetchTypes(room.floor().stream().map(gbuild.room.FloorFurni::typeId).distinct().toList());
                visuals.prefetch(gbuild.ui.TileMenu.OPTIONS.stream().map(gbuild.ui.TileMenu.Option::cls).filter(java.util.Objects::nonNull).toList());
                Platform.runLater(() -> loadPreset(presetList.getValue()));
            });
            sizes = FurniSizes.of(furniData);
            StackTiles.setFurniData(t -> furniData.isReady() ? furniData.getFloorItemName(t) : null, t -> sizes.dims(t));
            visuals.setData(t -> furniData.isReady() ? furniData.getFloorItemName(t) : null, c -> {
                if (!furniData.isReady()) return -1;
                var d = furniData.getFloorItemDetails(c);
                if (d != null) return d.revision;
                var w = furniData.getWallItemDetails(c);        // wall furni: for Juntar's picture widths
                return w == null ? -1 : w.revision;
            });
            ghost.setSizes(sizes);
            presetHost.setFurniData(furniData);
        });

        room.addListener(() -> {
            Set<Integer> f = new HashSet<>(), w = new HashSet<>();
            room.floor().forEach(x -> f.add(x.id()));
            room.wall().forEach(x -> w.add(x.id()));
            selection.retainExisting(f, w);
            Platform.runLater(this::refresh);
        });
        selection.addListener(d -> {
            Platform.runLater(this::refresh);
            visuals.prefetchTypes(selection.floorIds().stream().map(room::floor)
                    .flatMap(java.util.Optional::stream).map(gbuild.room.FloorFurni::typeId).distinct().toList());
            FurniDataTools fd = presetHost == null ? null : presetHost.getFurniDataTools();
            if (fd != null && fd.isReady())                   // wall pictures, ready for Juntar
                visuals.prefetch(selection.wallIds().stream().map(room::wall).flatMap(java.util.Optional::stream)
                        .map(w -> fd.getWallItemName(w.typeId())).filter(java.util.Objects::nonNull).distinct().toList());
        });
        Platform.runLater(this::refreshPresetList);
        log("G-Build conectado. Entre num quarto.");
    }

    @Override
    public void onEndConnection() {
        if (screen != null) screen.removeAll();
        // G-Earth let go of us (extension stopped or restarted): a leftover copy would keep reading the test channel
        // and the window would stay open doing nothing, so this process ends.
        log("G-Earth desconectou o G-Build: fechando.");
        Thread exit = new Thread(() -> { sleepQuietly(300); Platform.exit(); System.exit(0); }, "gbuild-exit");
        exit.setDaemon(true);
        exit.start();
    }

    /** Habbo Companion: the game closed; the app stays open and waits for it again. */
    public void gameGone() {
        Platform.runLater(() -> arm(false, false));
        log("O Habbo fechou. Quando abrir de novo eu reconecto sozinho.");
    }

    private final java.util.Map<Integer, String> shortNames = new java.util.concurrent.ConcurrentHashMap<>();

    /** The packet's name without the list's suffix ("ChatMessageEvent" → "Chat"); null when the list does not know it. */
    private String shortName(HMessage.Direction d, int header) {
        int key = d == HMessage.Direction.TOSERVER ? header : -1 - header;
        String known = shortNames.get(key);
        if (known != null) return known.isEmpty() ? null : known;
        gearth.services.packet_info.PacketInfoManager m = getPacketInfoManager();
        gearth.services.packet_info.PacketInfo i = m == null ? null : m.getPacketInfoFromHeaderId(d, header);
        if (i == null || i.getName() == null) return null;      // not cached: the list may arrive later
        String n = i.getName().replaceFirst("(MessageComposer|MessageEvent|Composer|Event)$", "");
        shortNames.put(key, n);
        return n;
    }

    /** A packet by short name ("Dance"), whatever the hotel's packet list calls it; false when it cannot be sent. */
    private boolean sendNamed(boolean toServer, String name, Object... args) {
        HMessage.Direction d = toServer ? HMessage.Direction.TOSERVER : HMessage.Direction.TOCLIENT;
        String real = gbuild.character.PacketNames.resolve(getPacketInfoManager(), d, name);
        if (real == null) return false;
        HPacket p = new HPacket(real, d, args);
        return toServer ? sendToServer(p) : sendToClient(p);
    }

    /** A line in the log from the app around G-Build (connection state, engine warnings). */
    public void note(String s) { log(s); }

    /** Habbo Companion: told when the game says who is playing (the player is inside the hotel). */
    public java.util.function.Consumer<String> onLogin = name -> { };

    /** Window closed: nothing of G-Build stays in the room, and clicks work normally again. */
    @Override
    public void onHide() {
        if (picker != null) picker.setSelectionMode(false);
        Platform.runLater(() -> arm(false, false));
        if (screen != null) screen.removeAll();
    }

    @Override
    public void onShow() {
        if (screen != null) screen.restore();
        firstRunPresets();
    }

    // ---------------------------------------------------------------- actions

    private boolean running() { return copyRunner != null && copyRunner.running(); }

    /**
     * Waits for one clicked floor square in game. The walk request has the exact square; a click on a furni only
     * guesses (its own square) and is used if no walk follows (a walkable furni sends both).
     */
    private void awaitTile(TilePick.OnTile then) {
        if (picker == null) { log("Conecte o G-Build ao jogo primeiro."); return; }
        tilePick.await(then);
        picker.pickNext(id -> room.floor(id).ifPresent(f -> {
            long r = tilePick.hint(f.x(), f.y());
            if (r >= 0) later(300, () -> tilePick.settle(r));
        }));
    }

    private static void later(long ms, Runnable r) {
        Thread t = new Thread(() -> { sleepQuietly(ms); r.run(); }, "gbuild-later");
        t.setDaemon(true);
        t.start();
    }

    /** Área: two clicked floor squares; every floor furni with a tile inside is selected (white outline). */
    private void markArea() {
        status("Clique no primeiro canto, no chão do quarto.");
        awaitTile((x1, y1) -> {
            status("Agora o outro canto.");
            awaitTile((x2, y2) -> {
                Set<Integer> all = Area.floorIds(room, sizes, x1, y1, x2, y2);
                Set<Integer> ids = withoutExcluded(all);
                selection.set(ids, Set.of());
                status("Área: " + ids.size() + " mobis" + (all.size() > ids.size() ? " (" + (all.size() - ids.size()) + " de fora)." : "."));
                Platform.runLater(() -> arm(false, false));
            });
        });
    }

    /** Parede: every chosen wall furni goes to this position (copied, pasted or typed). */
    private void moveWallsTo(String text) {
        gbuild.room.WallLocation to = gbuild.room.WallLocation.tryParse(text);
        if (to == null) { log("Posição inválida. Exemplo: :w=3,5 l=12,30 l"); return; }
        if (walls == null) { log("Conecte o G-Build ao jogo primeiro."); return; }
        int n = selection.wallIds().size();
        String why = walls.placeAt(selection.wallIds(), to);
        if (why != null) { log(why); return; }
        root.requestFocus();
        log((n == 1 ? "Mobi levado para " : n + " mobis levados para ") + to.format());
        refresh();
    }

    private String startCopy() {
        if (copyRunner == null) return "Conecte o G-Build ao jogo primeiro.";
        runLine = null;
        String why = copyRunner.start(ghost, source(), copyIncomplete.isSelected(), this::runStatus);
        if (why == null) log("Colocando a cópia (" + SOURCE_LABELS[sourceIdx()].toLowerCase() + ")...");
        return why;
    }

    private String placePreset() {
        if (presets == null) return "Conecte o G-Build ao jogo primeiro.";
        runLine = null;
        String why = presets.place(source(), copyIncomplete.isSelected(), this::runStatus);
        if (why == null) log("Colocando o preset (" + SOURCE_LABELS[sourceIdx()].toLowerCase() + ")...");
        return why;
    }

    /** Shows the loaded preset's ghost (Clicar no chão / Encaixar); with Colocar direto it is placed at once. */
    private void presetAt(java.util.function.Supplier<String> showGhost) {
        if (presets == null) { log("Conecte o G-Build ao jogo primeiro."); return; }
        String why = showGhost.get();
        if (why != null) { log(why); return; }
        if (presetDirect.isSelected()) ghostDo(this::placePreset);
        render();
    }

    private ItemSource source() { return SOURCES[sourceIdx()]; }

    private int sourceIdx() {
        for (int i = 0; i < sourceOptions.length; i++) if (sourceOptions[i] != null && sourceOptions[i].isSelected()) return i;
        return 0;
    }

    private Node sourceGrid() {
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(8);
        for (int i = 0; i < sourceOptions.length; i++) {
            GridPane.setHgrow(sourceOptions[i], Priority.ALWAYS);
            GridPane.setFillWidth(sourceOptions[i], true);
            g.add(sourceOptions[i], i % 2, i / 2);
        }
        ColumnConstraints half = new ColumnConstraints();
        half.setPercentWidth(50);
        g.getColumnConstraints().setAll(half, half);
        return g;
    }

    /** Progress of a copy or preset shows in the status line; the end, failures and warnings go to the log too. */
    private void runStatus(String s) {
        runLine = s;
        // a copy done with Manter seleção on keeps the furni chosen (the ghost comes back when the run ends)
        if (s.startsWith("Cópia pronta") || s.startsWith("Preset colocado"))
            Platform.runLater(() -> {
                if (current.placesPreset() || keepSel.isSelected()) ghost.cancel();
                else screen.clearSelection();
            });
        if (gbuild.ui.Notice.progress(s)) trace(s);      // each furni and phase: the log file only, no notice
        else log(s);
        Platform.runLater(this::refresh);
    }

    /** Opens a folder picker (already at the G-Presets folder when one is found) and copies the presets in it. */
    /**
     * Each wall furni's picture edges (left, right from its anchor) as the game draws it on its wall (left wall:
     * direction 2, right wall: 4). Null while a picture is still being read: then its file is asked for.
     */
    private java.util.Map<Integer, int[]> wallEdges(java.util.Set<Integer> ids) {
        FurniDataTools fd = presetHost == null ? null : presetHost.getFurniDataTools();
        java.util.Map<Integer, int[]> out = new java.util.HashMap<>();
        if (fd == null || !fd.isReady()) return out;
        java.util.List<String> missing = new java.util.ArrayList<>();
        for (int id : ids) {
            gbuild.room.WallFurni w = room.wall(id).orElse(null);
            String cls = w == null ? null : fd.getWallItemName(w.typeId());
            if (cls == null) continue;
            java.util.List<FurniVisuals.Drawn> d = visuals.drawing(cls, w.loc().left() ? 2 : 4);
            if (d == null) { missing.add(cls); continue; }
            java.util.List<double[]> parts = new java.util.ArrayList<>();
            for (FurniVisuals.Drawn p : d) parts.add(new double[]{p.dx(), p.image().getWidth()});
            int[] e = gbuild.wall.WallRow.edges(parts);
            if (e != null) out.put(id, e);
        }
        if (missing.isEmpty()) return out;
        if (!visuals.failed(missing)) { visuals.prefetch(missing); return null; }
        return out;                                        // files that cannot be read: 32 px is assumed for those
    }

    /** Area hiders in the room, read from the data the game sent for each one. */
    private java.util.List<gbuild.copy.HiddenAreas.Area> hiddenAreas() {
        FurniDataTools fd = presetHost == null ? null : presetHost.getFurniDataTools();
        java.util.List<gbuild.copy.HiddenAreas.Area> out = new java.util.ArrayList<>();
        if (fd == null || !fd.isReady()) return out;
        for (gbuild.room.FloorFurni f : room.floor()) {
            String cls = fd.getFloorItemName(f.typeId());
            if (cls == null || !cls.startsWith(gbuild.copy.HiddenAreas.HIDER_CLASS)) continue;
            items.get(f.id()).ifPresent(item -> {
                if (item.getStuff() instanceof java.util.List<?> data) {
                    java.util.List<Integer> ints = new java.util.ArrayList<>();
                    for (Object o : data) if (o instanceof Integer i) ints.add(i);
                    gbuild.copy.HiddenAreas.Area.of(ints).ifPresent(out::add);
                }
            });
        }
        return out;
    }

    private void importFromGPresets() {
        java.nio.file.Path ours = java.nio.file.Path.of(PresetConfigUtils.presetPath());
        javafx.stage.DirectoryChooser chooser = new javafx.stage.DirectoryChooser();
        chooser.setTitle("Escolha a pasta dos presets (G-Presets, G-Build ou G-Earth)");
        java.util.List<java.nio.file.Path> known = gbuild.presets.GPresetsImport.findAll(ours, presetRoots());
        java.io.File start = (known.isEmpty()
                ? java.nio.file.Path.of(System.getProperty("user.home"), "Downloads") : known.get(0)).toFile();
        if (start.isDirectory()) chooser.setInitialDirectory(start);
        java.io.File picked = chooser.showDialog(importGPresets.getScene() == null ? null : importGPresets.getScene().getWindow());
        if (picked == null) return;
        try {
            java.util.List<java.nio.file.Path> from = gbuild.presets.GPresetsImport.inPicked(picked.toPath(), ours);
            if (from.isEmpty()) { status("Não achei presets nessa pasta. Escolha a pasta do G-Presets, do G-Build ou do G-Earth."); return; }
            int copied = 0, skipped = 0;
            for (java.nio.file.Path f : from) {
                gbuild.presets.GPresetsImport.Result r = gbuild.presets.GPresetsImport.copy(f, ours);
                copied += r.copied();
                skipped += r.skipped();
            }
            status(copied + (copied == 1 ? " preset importado" : " presets importados")
                    + (skipped > 0 ? " (" + skipped + " já existiam)." : "."));
            refreshPresetList();
        } catch (java.io.IOException | RuntimeException ex) {
            status("Não deu para importar: " + ex.getMessage());
        }
    }

    /** Copies presets from every G-Presets / G-Build folder found: {copied, skipped, folders}. */
    private static int[] importPresets(java.nio.file.Path ours) throws java.io.IOException {
        java.util.List<java.nio.file.Path> from = gbuild.presets.GPresetsImport.findAll(ours, presetRoots());
        int copied = 0, skipped = 0;
        for (java.nio.file.Path f : from) {
            gbuild.presets.GPresetsImport.Result r = gbuild.presets.GPresetsImport.copy(f, ours);
            copied += r.copied();
            skipped += r.skipped();
        }
        return new int[]{copied, skipped, from.size()};
    }

    /** Where people keep G-Earth. */
    private static java.util.List<java.nio.file.Path> presetRoots() {
        java.nio.file.Path home = java.nio.file.Path.of(System.getProperty("user.home"));
        java.util.List<java.nio.file.Path> roots = new java.util.ArrayList<>();
        for (String d : new String[]{"Downloads", "Documents", "Desktop", "OneDrive/Desktop", "OneDrive/Documents",
                "OneDrive/Área de Trabalho", "OneDrive/Documentos"})
            roots.add(home.resolve(d));
        return roots;
    }

    /** The installed app keeps presets in AppData: on its first start it brings in the ones G-Earth already has. */
    private void firstRunPresets() {
        if (System.getProperty("gbuild.home") == null) return;
        java.nio.file.Path ours = java.nio.file.Path.of(PresetConfigUtils.presetPath());
        try (java.util.stream.Stream<java.nio.file.Path> files = java.nio.file.Files.isDirectory(ours)
                ? java.nio.file.Files.list(ours) : java.util.stream.Stream.empty()) {
            if (files.anyMatch(f -> f.toString().endsWith(".json"))) return;
        } catch (java.io.IOException e) {
            return;
        }
        Thread t = new Thread(() -> {
            try {
                int[] r = importPresets(ours);
                if (r[0] > 0) Platform.runLater(() -> {
                    log(r[0] + (r[0] == 1 ? " preset trazido" : " presets trazidos") + " do G-Earth (G-Presets e G-Build).");
                    refreshPresetList();
                });
            } catch (java.io.IOException | RuntimeException ignored) {
                // nothing found or no access: the Configurações button can try again
            }
        }, "presets-first-run");
        t.setDaemon(true);
        t.start();
    }

    private void refreshPresetList() {
        String was = presetList.getValue();
        java.util.List<String> names = presets != null ? presets.list()
                : PresetConfigUtils.listPresets().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
        allPresets = java.util.List.copyOf(names);
        filterPresets();
        if (was != null && names.contains(was)) presetList.setValue(was);
        if (names.isEmpty()) preview.clear("Nenhum preset salvo");
    }

    /** Shows in the list only the presets whose name matches the search; the one chosen stays chosen. */
    private void filterPresets() {
        java.util.List<String> shown = gbuild.presets.PresetSearch.filter(allPresets, presetSearch.getText());
        String was = presetList.getValue();
        filteringPresets = true;
        try {
            presetList.getItems().setAll(shown);
            if (was != null && allPresets.contains(was)) presetList.setValue(was);
        } finally {
            filteringPresets = false;
        }
        boolean searching = !presetSearch.getText().isBlank();
        presetList.setPromptText(!searching ? "Escolha um preset"
                : shown.isEmpty() ? "Nenhum preset com esse nome"
                : shown.size() + " de " + allPresets.size() + " presets");
    }

    private void loadPreset(String name) {
        if (name == null) {
            shownPreset = null;
            preview.clear(allPresets.isEmpty() ? "Nenhum preset salvo" : "Escolha um preset");
            presetInfo.setText("");
            if (current == Screen.IMPORTAR) render(); else refresh();
            return;
        }
        PresetConfig cfg = presets != null ? presets.load(name) : PresetConfigUtils.loadPreset(name);
        shownPreset = cfg;
        if (cfg == null) { preview.clear("Não consegui ler este preset"); presetInfo.setText(""); render(); return; }
        java.util.function.Predicate<String> known = presets != null ? presets::known : c -> true;
        preview.show(cfg, presets != null ? presets::dims : c -> new int[]{1, 1}, c -> known.test(c) && !typeFilter.excluded(c));
        gbuild.ui.Motion.zoomIn(preview);
        visuals.prefetch(cfg.getFurniture().stream().map(f -> f.getClassName()).distinct().toList());
        long wireds = cfg.getFurniture().stream().filter(f -> f.getClassName().startsWith("wf_")).count();
        long unknown = cfg.getFurniture().stream().filter(f -> !known.test(f.getClassName())).count();
        long left = cfg.getFurniture().stream().filter(f -> typeFilter.excluded(f.getClassName())).count();
        presetInfo.setText(cfg.getFurniture().size() + " mobis" + (wireds > 0 ? " · " + wireds + " wireds" : "")
                + (left > 0 ? " · " + left + " de fora" : "")
                + (unknown > 0 ? " · " + unknown + " desconhecidos ficam de fora" : "")
                + (cfg.getFloorPlan() != null ? " · com piso" : ""));
        if (current == Screen.IMPORTAR) render(); else refresh();
    }

    private static int sourceIndex(String saved) {
        for (int i = 0; i < SOURCES.length; i++) if (SOURCES[i].name().equals(saved)) return i;
        return 0;
    }

    private static String setting(String key, String fallback) {
        try {
            Object v = utils.Cacher.get(key, SETTINGS);
            return v == null ? fallback : String.valueOf(v);
        } catch (RuntimeException e) { return fallback; }
    }

    private static void saveSetting(String key, Object value) {
        try { utils.Cacher.put(key, value, SETTINGS); } catch (RuntimeException ignored) { }
    }

    /** Runs a ghost action; a returned text is a problem to show. */
    private void ghostDo(java.util.function.Supplier<String> action) {
        if (ghost == null) { log("Conecte o G-Build ao jogo primeiro."); return; }
        report(action.get());
        refresh();
    }

    private void report(String why) { if (why != null) log(why); }

    /** The class of the stack tile the ghost and the importer would use now (null: none in the room). */
    private String tileInUse() {
        if (ghost == null) return null;
        int id = ghost.stackTile();
        int type = id < 0 ? -1 : room.floor(id).map(gbuild.room.FloorFurni::typeId).orElse(-1);
        return gbuild.ui.TileMenu.OPTIONS.stream().filter(o -> o.typeId() == type && type != 0)
                .map(gbuild.ui.TileMenu.Option::cls).findFirst().orElse(null);
    }

    private void chooseTile(int i) {
        if (i != 1) saveSetting("tile", i);
        if (ghost == null) return;
        if (i == 1) pickStackTile();
        else { picker.cancelPick(); ghost.setTileType(gbuild.ui.TileMenu.OPTIONS.get(i).typeId()); }
        refresh();
    }

    private void chooseSteps(int i) {
        saveSetting("steps", i);
        if (ghost != null) ghost.setFollowFloor(i == 1);
    }

    private void pickStackTile() {
        selectionOff();
        status("Clique numa lajota no quarto.");
        picker.pickNext(id -> {
            int type = room.floor(id).map(f -> f.typeId()).orElse(-1);
            if (StackTiles.isStackTile(type)) { ghost.setStackTile(id); log("Lajota " + StackTiles.label(type) + " escolhida."); }
            else log("Isso não é uma lajota. Abra o botão da lajota e escolha de novo.");
            Platform.runLater(this::refresh);
        });
    }

    /** The import screen changes shape with the ghost (list + maquete ↔ ghost controls). */
    private boolean importHadGhost = false;

    private void onGhostChange() {
        boolean on = ghost.active();
        if (current.placesPreset() && on != importHadGhost) { importHadGhost = on; render(); }
        else refresh();
    }

    private void refresh() {
        boolean on = ghost != null && ghost.active(), editing = on && ghost.block() != null;
        boolean busy = running();
        ghostCancel.setDisable(!editing || busy);
        pad.setDisable(current != Screen.PAREDE && !editing);
        heightPad.setDisable(!editing);
        ghostCcw.setDisable(!editing);
        ghostMirrorX.setDisable(!editing);
        ghostMirrorY.setDisable(!editing);
        typesMenu.refresh();
        if (current == Screen.PAREDE && !wallPos.isFocused()) {
            gbuild.room.WallLocation at = walls == null ? null : walls.position(selection.wallIds());
            wallPos.setText(at == null ? "" : at.format());
            if (at != null) (at.left() ? wallLeft : wallRight).setSelected(true);
        }
        wallLeft.setDisable(selection.wallIds().isEmpty());
        wallRight.setDisable(selection.wallIds().isEmpty());
        wallPosCopy.setDisable(selection.wallIds().isEmpty());
        wallPosPaste.setDisable(selection.wallIds().isEmpty());
        ghostCw.setDisable(!editing);
        hideOriginals.setDisable(!editing || current.placesPreset());
        hideOriginals.setSelected(editing && ghost.view() == GhostController.View.GHOST);
        wallJoin.setDisable(selection.wallIds().size() < 2);
        if (ghostLine != null) { ghostLine.setVisible(editing); ghostLine.setManaged(editing); }
        int undos = current == Screen.PAREDE ? (walls == null ? 0 : walls.undoCount()) : (ghost == null ? 0 : ghost.undoCount());
        undoBtn.setDisable(undos == 0 || (current != Screen.PAREDE && on));
        undoCount.setText(String.valueOf(undos));
        undoCount.setVisible(undos > 0);
        undoCount.setManaged(undos > 0);
        presetFit.setDisable(presets == null || !presets.hasOrigin());
        String line = runLine;
        String brief = ghost == null ? "" : busy && line != null ? "Colocando…" : ghost.brief();
        ghostStatus.setText(brief);
        tileMenu.refresh();
        int f = selection.floorIds().size(), w = selection.wallIds().size();
        int n = current == Screen.PAREDE ? w : current == Screen.APAGAR ? f + w : f;
        String was = selCount.getText();
        selCount.setText(String.valueOf(n));
        if (n > 0 && was != null && !was.equals(selCount.getText())) gbuild.ui.Motion.pop(selCount);
        selCount.setVisible(n > 0);
        selCount.setManaged(n > 0);
        selCount.setTooltip(new Tooltip(current == Screen.PAREDE ? w + " de parede"
                : f + " mobis" + (w > 0 && current != Screen.EXPORTAR ? " + " + w + " de parede" : "")));
        roomInfo.setText(f + " mobis · piso incluído");
        String roomName = roomNames.get(roomId);
        gbuild.ui.Motion.fadeText(roomBadge, !room.inRoom() ? "Fora de um quarto" : (roomName != null ? roomName : "Quarto " + room.width() + "×" + room.height()));
        roomBadge.setTooltip(new Tooltip(room.inRoom() ? room.width() + "×" + room.height() + " · " + room.floor().size() + " mobis" : ""));
        roomDot.getStyleClass().setAll("gb-dot", room.inRoom() ? "on" : "off");
        if (current == Screen.EXPORTAR && !settingsOpen) updateExportPreview();
        updateMain();
    }

    private void onMove(Direction d, int step) {
        if (current == Screen.PAREDE) {
            if (walls == null) { log("Conecte o G-Build ao jogo primeiro."); return; }
            (wallSpot.has(d) ? wallSpot : wallNudge).press(d);
            return;
        }
        if (ghost == null) { log("Conecte o G-Build ao jogo primeiro."); return; }
        report(ghost.arrow(d, step));
    }

    private void onWallMove(int dx, int dy, int dox, int doy) {
        if (walls == null) { log("Conecte o G-Build ao jogo primeiro."); return; }
        report(walls.nudge(selection.wallIds(), dx, dy, dox, doy));
        Platform.runLater(this::refresh);
    }

    private void onWallSide(boolean left) {
        if (walls == null) { log("Conecte o G-Build ao jogo primeiro."); return; }
        report(walls.side(selection.wallIds(), left));
        Platform.runLater(this::refresh);
    }

    private void onHeight(int hundredths) {
        if (ghost == null || current == Screen.PAREDE) return;
        report(ghost.heightStep(hundredths));
    }

    private static void sleepQuietly(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    // ---------------------------------------------------------------- test channel

    /** Test channel (file G-Build-cmd.txt next to the jar): hex FULLHEX | height HUNDREDTHS | move NUMPAD STEP | ... */
    private void debugCommand(String line) {
        try {
            if (line.startsWith("hex ")) sendToClient(new HPacket(java.util.HexFormat.of().parseHex(line.substring(4).trim())));
            else if (line.startsWith("ghost ")) ghostCommand(line.substring(6).trim());
            else if (line.startsWith("sel ")) selCommand(line.substring(4).trim());
            else if (line.startsWith("screen ")) Platform.runLater(() -> show(Screen.valueOf(line.substring(7).trim().toUpperCase())));
            else if (line.startsWith("preset ")) presetCommand(line.substring(7).trim());
            else if (line.equals("room")) {
                for (gbuild.room.FloorFurni f : room.floor()) log("chão " + f.id() + " tipo " + f.typeId() + " (" + f.x() + "," + f.y()
                        + ") z " + f.z() + " dir " + f.rot() + " alt " + room.sizeZ(f.id()));
                for (gbuild.room.WallFurni w : room.wall()) log("parede " + w.id() + " tipo " + w.typeId() + " " + w.loc().format());
            }
            else if (line.startsWith("wired ")) { // wired A,B: read each config from the server and log it
                java.util.List<Integer> ids = new java.util.ArrayList<>(ids(line.substring(6).trim()));
                var exporter = presetHost.getExporter();
                ids.forEach(exporter::forget);
                exporter.exportIds(ids, cfg -> ids.forEach(i -> log("wired " + i + ": " + exporter.describeCached(i))),
                        why -> log("wired: " + why));
            }
            else if (line.equals("inv")) { // floor items in the inventory the copy can use: type × count (class)
                java.util.Map<Integer, Integer> count = new java.util.TreeMap<>();
                for (var it : presetHost.getInventory().getInventoryItems())
                    if (it.getType() == gearth.extensions.parsers.HProductType.FloorItem) count.merge(it.getTypeId(), 1, Integer::sum);
                FurniDataTools fd = presetHost.getFurniDataTools();
                count.forEach((t, n) -> log("inventário: tipo " + t + " × " + n + (fd != null ? " (" + fd.getFloorItemName(t) + ")" : "")));
                log("inventário: " + presetHost.getInventory().getState() + ", " + count.size() + " tipos de chão");
            }
            else if (line.equals("floorcode")) log("piso:\n" + room.floorCode());
            else if (line.startsWith("tile ")) { // tile X Y: as if that floor tile were clicked
                String[] a = line.split("\\s+");
                log("tile: " + (tilePick.offer(Integer.parseInt(a[1]), Integer.parseInt(a[2])) ? "usado" : "ninguém esperava"));
            }
            else if (line.startsWith("sniff ")) sniffer.setOn(line.endsWith("on"));
            else if (line.startsWith("height ")) onHeight(Integer.parseInt(line.substring(7).trim()));
            else if (line.startsWith("move ")) {
                String[] a = line.split("\\s+");
                onMove(Direction.fromNumpad(Integer.parseInt(a[1])), Integer.parseInt(a[2]));
            }
            else if (line.equals("undo")) Platform.runLater(this::undo);
            else if (line.startsWith("wall ")) {      // wall join | wall copy | wall paste
                String w = line.substring(5).trim();
                Platform.runLater(() -> (w.equals("join") ? wallJoin : w.equals("copy") ? wallPosCopy : wallPosPaste).fire());
            }
            else if (line.startsWith("extra ")) {     // extra afk on|off|tick | extra HIDE_BUBBLES on|off
                String[] a = line.split("\\s+");
                if (a[1].equals("afk")) {
                    if (a[2].equals("tick")) extras.tick(Long.MAX_VALUE / 2);
                    else extras.setAntiAfk(a[2].equals("on"), System.currentTimeMillis());
                } else extras.set(gbuild.character.Extras.Option.valueOf(a[1]), a[2].equals("on"));
            }
            else if (line.startsWith("act ")) {      // act dance N | sign N | gesture N | sit on|off | tryon FIGURE | back | people
                String[] a = line.split("\\s+");
                Object r = switch (a[1]) {
                    case "dance" -> charActions.dance(Integer.parseInt(a[2]));
                    case "sign" -> charActions.sign(Integer.parseInt(a[2]));
                    case "gesture" -> charActions.expression(Integer.parseInt(a[2]));
                    case "sit" -> charActions.sit(a[2].equals("on"));
                    case "tryon" -> charActions.tryOn(new gbuild.character.Look("", people.myLook().gender(), a[2]));
                    case "back" -> charActions.stopTryingOn();
                    case "people" -> "eu " + people.myIndex() + " " + people.myName() + ", outros " + people.others().stream()
                            .map(x -> x.index() + ":" + x.name()).toList();
                    default -> "?";
                };
                log("ação " + a[1] + ": " + r);
            }
            else if (line.equals("main")) Platform.runLater(() -> { if (!mainBtn.isDisabled()) mainRun.run(); });
            else if (line.equals("state")) Platform.runLater(() -> log("estado: tela " + current + ", armado " + armed
                    + " (pontos " + dotMobis.isOn() + "/" + dotArea.isOn() + "/" + dotWall.isOn() + "), botão \"" + mainBtn.getText()
                    + "\"" + (mainBtn.isDisabled() ? " desligado" : "") + ", escolhidos " + selection.floorIds().size() + " + parede "
                    + selection.wallIds() + ", posição " + wallPos.getText() + ", desfazer " + undoCount.getText()
                    + ", contagem " + selCount.getText()));
            else { log("teste desconhecido: " + line); return; }
            log("teste: " + line);
        } catch (RuntimeException e) {
            log("teste falhou: " + line + " (" + e + ")");
        }
    }

    /** preset list | load NAME | click | at X Y | fit | place | save NAME | area | whole */
    private void presetCommand(String c) {
        String[] a = c.split("\\s+", 2);
        Platform.runLater(() -> {
            switch (a[0]) {
                case "list" -> log("presets: " + presets.list());
                case "load" -> { presetList.setValue(a[1]); loadPreset(a[1]); log("preset: " + presetInfo.getText()); }
                case "click" -> presetClick.fire();
                case "at" -> {
                    String[] xy = a[1].split("\\s+");
                    presetAt(() -> presets.showAt(Integer.parseInt(xy[0]), Integer.parseInt(xy[1])));
                }
                case "fit" -> presetFit.fire();
                case "place" -> ghostDo(this::placePreset);
                case "save" -> { presetName.setText(a[1]); savePreset(); }
                case "area" -> markArea();
                case "whole" -> pickRoom.setSelected(true);
                default -> log("preset: comando desconhecido " + c);
            }
        });
    }

    /** sel ids A,B,C | sel walls A,B | sel clear | sel mode on|off */
    private void selCommand(String c) {
        String[] a = c.split("\\s+");
        switch (a[0]) {
            case "ids" -> selection.set(ids(a[1]), selection.wallIds());
            case "walls" -> selection.set(selection.floorIds(), ids(a[1]));
            case "clear" -> screen.clearSelection();
            case "mode" -> {
                boolean on = a[1].equals("on");
                Platform.runLater(() -> arm(on, false));
            }
            default -> log("sel: comando desconhecido " + c);
        }
        log("seleção: " + selection.floorIds() + " parede " + selection.wallIds());
    }

    private static Set<Integer> ids(String csv) {
        Set<Integer> ids = new java.util.LinkedHashSet<>();
        for (String x : csv.split(",")) ids.add(Integer.parseInt(x.trim()));
        return ids;
    }

    /** ghost confirm | place | cancel | cw | ccw | hide | show | follow on|off | tile ID | tilefx TYPE ANIM EASING RRGGBB */
    private void ghostCommand(String c) {
        String[] a = c.split("\\s+");
        switch (a[0]) {
            case "confirm" -> ghostDo(() -> ghost.confirm());
            case "place" -> ghostDo(() -> ghost.allocate());
            case "mode" -> Platform.runLater(() -> show(a[1].equals("copy") ? Screen.COPIAR : Screen.MOVER));
            case "copy" -> ghostDo(this::startCopy);
            case "stop" -> copyRunner.stop();
            case "source" -> {
                int i = sourceIndex(a[1]);
                Platform.runLater(() -> sourceOptions[i].setSelected(true));
                log("origem: " + SOURCE_LABELS[i]);
            }
            case "cancel" -> ghost.cancel();
            case "undo" -> report(ghost.undo());
            case "restore" -> { // restore ID:X:Y:Z:DIR,...
                java.util.List<gbuild.room.FloorFurni> spots = new java.util.ArrayList<>();
                for (String t : a[1].split(",")) {
                    String[] v = t.split(":");
                    int id = Integer.parseInt(v[0]);
                    int type = room.floor(id).map(gbuild.room.FloorFurni::typeId).orElse(0);
                    spots.add(new gbuild.room.FloorFurni(id, type, Integer.parseInt(v[1]), Integer.parseInt(v[2]),
                            Double.parseDouble(v[3]), Integer.parseInt(v[4])));
                }
                report(ghost.restore("Devolver " + spots.size() + " mobi(s)", spots));
            }
            case "cw" -> ghost.rotate(true);
            case "ccw" -> ghost.rotate(false);
            case "hide" -> ghost.setOriginalsVisible(false);
            case "show" -> ghost.setOriginalsVisible(true);
            case "follow" -> ghost.setFollowFloor(a[1].equals("on"));
            case "tile" -> ghost.setStackTile(Integer.parseInt(a[1]));
            case "tiletype" -> ghost.setTileType(Integer.parseInt(a[1]));
            case "tilefx" -> ghost.setTileEffect(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]),
                    Integer.parseInt(a[4], 16));
            default -> log("ghost: comando desconhecido " + c);
        }
        log("fantasma: " + ghost.summary());
    }

    private static Path appDir() {
        String home = System.getProperty("gbuild.home");      // the installed app: %APPDATA%\Habbo Companion
        if (home != null) return Path.of(home);
        try {
            return Path.of(GBuild.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParent();
        } catch (Exception e) {
            return Path.of(".");
        }
    }

    /** A short note in the status line only (prompts, progress). */
    private void status(String s) {
        notices.say(s);
    }

    /** The log: the status line shows the newest line; the folded Registro keeps them all (and the file, for tests). */
    private void log(String s) {
        notices.log(s);
        trace(s);
    }

    /** Only the log file (G-Build.log), for looking into a problem later; nothing on screen. */
    private void trace(String s) {
        String line = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) + "  " + s + "\n";
        try {
            java.nio.file.Files.writeString(appDir().resolve("G-Build.log"), line, java.nio.charset.StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (Exception ignored) {
            // the file is only a copy for testing; the window keeps the log
        }
    }
}
