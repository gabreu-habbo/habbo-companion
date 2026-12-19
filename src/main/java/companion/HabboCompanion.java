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
        Scene scene = new Scene(root);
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
            public void started() { tool.onStartConnection(); }
            public void ended() { tool.gameGone(); }
        });
        tool.extension = local;
        tool.primaryStage = stage;
        tool.hostServices = getHostServices();
        tool.fieldsInitialized.fireEvent(Runnable::run);

        engine = new Engine(local::modifyMessage, e -> tool.note("Erro numa ferramenta: " + e), new Engine.Events() {
            public void status(Engine.Status s) { Platform.runLater(() -> tool.note(text(s))); }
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

    private void shutdown() {
        tool.onHide();
        Thread t = new Thread(() -> { engine.stop(); Platform.exit(); System.exit(0); }, "companion-exit");
        t.start();
    }
}
