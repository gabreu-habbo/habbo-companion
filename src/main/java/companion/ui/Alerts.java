package companion.ui;

import gearth.ui.titlebar.TitleBarController;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

import java.util.Optional;
import java.util.function.Consumer;

/** Engine warnings shown on the Habbo Companion window, in its style, and always written to the log. */
public final class Alerts {

    private static volatile Window owner;
    private static volatile String stylesheet;
    private static volatile Consumer<String> log = System.out::println;

    private Alerts() { }

    public static void setup(Window window, String css, Consumer<String> logTo) {
        owner = window;
        stylesheet = css;
        log = logTo;
    }

    public static TitleBarController wrap(Alert warning) {
        // TitleBarController has its own field named "alert": the subclass must not lean on that name
        TitleBarController c = new TitleBarController() {
            @Override public void showAlert() { show(warning, false); }
            @Override public Optional<ButtonType> showAlertAndWait() { return show(warning, true); }
        };
        c.alert = warning;
        return c;
    }

    private static Optional<ButtonType> show(Alert alert, boolean wait) {
        String text = alert.getContentText() != null && !alert.getContentText().isBlank() ? alert.getContentText() : alert.getHeaderText();
        log.accept("Aviso do motor: " + (text == null ? "(sem texto)" : text.replace('\n', ' ')));
        Runnable dress = () -> {
            if (owner != null && alert.getOwner() == null) alert.initOwner(owner);
            alert.setTitle("Habbo Companion");
            if (stylesheet != null) alert.getDialogPane().getStylesheets().add(stylesheet);
            alert.setOnShown(e -> WindowChrome.dress((javafx.stage.Stage) alert.getDialogPane().getScene().getWindow()));
        };
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> { dress.run(); alert.show(); });
            return Optional.empty();
        }
        dress.run();
        if (wait) return alert.showAndWait();
        alert.show();
        return Optional.empty();
    }
}
