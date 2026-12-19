package companion.engine;

import companion.ui.Alerts;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class AlertsTest {

    @Test
    void engineWarningsReachTheLog() throws Exception {
        try { Platform.startup(() -> { }); } catch (IllegalStateException alreadyRunning) { }
        List<String> log = new ArrayList<>();
        Alerts.setup(null, null, log::add);
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            Alert a = new Alert(Alert.AlertType.WARNING, "sem acesso ao hosts");
            Alerts.wrap(a).showAlert();
            a.close();
            done.countDown();
        });
        assertTrue(done.await(10, TimeUnit.SECONDS));
        assertEquals(List.of("Aviso do motor: sem acesso ao hosts"), log);
    }
}
