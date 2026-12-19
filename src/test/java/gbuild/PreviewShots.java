package gbuild;

import extension.tools.presetconfig.PresetConfig;
import gbuild.presets.PresetPreview;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.json.JSONObject;

import javax.imageio.ImageIO;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;

/** Not a test: renders the real preset preview for the design mocks. args: preset.json out.png */
public class PreviewShots {
    public static void main(String[] a) throws Exception {
        Platform.startup(() -> {});
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                PresetConfig cfg = new PresetConfig(new JSONObject(Files.readString(Path.of(a[0]))));
                PresetPreview p = new PresetPreview(366, 150);
                StackPane root = new StackPane(p);
                Scene s = new Scene(root, 366, 150, Color.web("#16171b"));
                s.getStylesheets().add(GBuild.class.getResource("/gbuild/styles.css").toExternalForm());
                p.show(cfg, c -> new int[]{1, 1});
                SnapshotParameters sp = new SnapshotParameters();
                sp.setFill(Color.TRANSPARENT);
                sp.setTransform(javafx.scene.transform.Transform.scale(2, 2));
                ImageIO.write(SwingFXUtils.fromFXImage(root.snapshot(sp, null), null), "png", new File(a[1]));
            } catch (Exception e) { e.printStackTrace(); }
            done.countDown();
        });
        done.await();
        Platform.exit();
    }
}
