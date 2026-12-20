package companion;

import com.aayushatharva.brotli4j.Brotli4jLoader;
import companion.engine.Engine;
import companion.engine.LocalExtension;
import companion.ui.Alerts;
import gbuild.GBuild;
import gearth.extensions.ExtensionInfo;
import gearth.services.packet_info.PacketInfoManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** Habbo Companion: G-Build and the character tools on G-Earth's engine, in one program with one window. */
public final class HabboCompanion extends Application {

    public static final String NAME = "Habbo Companion";

    private Engine engine;
    private GBuild tool;
    private final GameWatch watch = new GameWatch();
    private companion.ui.Gate gate;
    private final java.util.concurrent.atomic.AtomicBoolean closing = new java.util.concurrent.atomic.AtomicBoolean();

    public static void main(String[] args) {
        if (Elevation.relaunchIfNeeded(args)) return;   // the copy with administrator rights takes over
        DataDir.apply();
        try {
            Brotli4jLoader.ensureAvailability();   // packet names arrive compressed; G-Earth's own main does this
        } catch (Throwable e) {
            System.err.println("brotli: " + e);
        }
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        FXMLLoader loader = new FXMLLoader(GBuild.class.getResource("/gbuild/gbuild.fxml"));
        Parent root = loader.load();
        tool = loader.getController();
        String css = GBuild.class.getResource("/gbuild/styles.css").toExternalForm();
        // the connection screen covers the app until the player is in the hotel; then the app comes in
        gate = new companion.ui.Gate(HabboCompanion.class.getResource("/companion/icon-256.png"));
        Scene scene = new Scene(new javafx.scene.layout.StackPane(root, gate));
        gbuild.ui.Motion.install(scene);
        tool.onLogin = name -> gate.welcome(name, () -> gbuild.ui.Motion.enter(root, 0, 10));
        // the dark base G-Build was drawn on (G-Earth applied it around extension windows), then G-Build's own style
        scene.getStylesheets().add(GBuild.class.getResource("/gearth/ui/themes/G-Earth_Dark/styling.css").toExternalForm());
        scene.getStylesheets().add(css);
        stage.setTitle(NAME);
        stage.setScene(scene);
        stage.setMinWidth(380);
        stage.setMinHeight(300);
        Alerts.setup(stage, css, tool::note);

        LocalExtension local = new LocalExtension(GBuild.class.getAnnotation(ExtensionInfo.class), new LocalExtension.Wire() {
            public boolean toServer(gearth.protocol.HPacket p) { return engine.toServer(p); }
            public boolean toClient(gearth.protocol.HPacket p) { return engine.toClient(p); }
        });
        local.setConsole(tool::note);
        local.setTool(new LocalExtension.Lifecycle() {
            public void init() { tool.initExtension(); }
            public void started() { tool.onStartConnection(); watch.connected(GameWatch.clientRunning()); }
            public void ended() { watch.ended(); tool.gameGone(); Platform.runLater(gate::lost); }
        });
        tool.extension = local;
        tool.primaryStage = stage;
        tool.hostServices = getHostServices();
        tool.fieldsInitialized.fireEvent(Runnable::run);

        engine = new Engine(local::modifyMessage, e -> tool.note("Erro numa ferramenta: " + e), new Engine.Events() {
            public void status(Engine.Status s) { Platform.runLater(() -> { gate.status(s); tool.note(text(s)); }); }
            public void connected(Engine.Hotel hotel, PacketInfoManager packets) { local.connected(hotel, packets); }
            public void disconnected() { local.onEndConnection(); }
        });

        engine.trustToServer(java.util.List.of("UpdateFigureData", "Dance", "Sign", "AvatarExpression", "ChangePosture", "ChangeMotto"));
        local.initExtension();
        stage.setOnCloseRequest(e -> shutdown());
        Runtime.getRuntime().addShutdownHook(new Thread(engine::stop, "companion-stop"));
        stage.show();
        companion.ui.WindowChrome.dress(stage);
        tool.onShow();
        engine.start();
        watchGame();
    }

    /** Closes the app with the game: checks every 2 s, once the game left, whether Habbo.exe is gone too. */
    private void watchGame() {
        Thread t = new Thread(() -> {
            while (!closing.get()) {
                try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
                if (watch.shouldClose(GameWatch::clientRunning)) {
                    tool.note("O Habbo fechou: fechando o Habbo Companion.");
                    Platform.runLater(this::shutdown);
                    return;
                }
            }
        }, "companion-game-watch");
        t.setDaemon(true);
        t.start();
    }

    private static String text(Engine.Status s) {
        return switch (s) {
            case STARTING -> "Preparando a conexão...";
            case WAITING -> "Pronto. Abra o Habbo (ou recarregue a página do jogo).";
            case JOINING -> "O Habbo abriu: esperando o login terminar...";
            case CONNECTED -> "Conectado ao Habbo. Entre num quarto.";
            case NO_PERMISSION -> "Não consegui preparar a conexão: o Habbo Companion precisa poder editar o arquivo hosts do Windows.";
            case STOPPED -> "Conexão encerrada.";
        };
    }

    /** Ends the process every time: if putting the connection back hangs, it is cut after 8 s, never left in the background. */
    private void shutdown() {
        if (!closing.compareAndSet(false, true)) return;
        try { tool.onHide(); } catch (RuntimeException ignored) { }
        Thread guard = new Thread(() -> {
            try { Thread.sleep(8000); } catch (InterruptedException ignored) { }
            Runtime.getRuntime().halt(0);
        }, "companion-exit-guard");
        guard.setDaemon(true);
        guard.start();
        Thread t = new Thread(() -> {
            try { engine.stop(); } catch (RuntimeException ignored) { }
            Platform.exit();
            System.exit(0);
        }, "companion-exit");
        t.start();
    }
}
