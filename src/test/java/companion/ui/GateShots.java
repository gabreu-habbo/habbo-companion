package companion.ui;

import companion.engine.Engine;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.util.Duration;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.concurrent.CountDownLatch;

/** Pictures of the connection screen at each stage and in the middle of the entrance (not a test). */
public class GateShots {

    public static void main(String[] args) throws Exception {
        File out = new File(args[0]);
        out.mkdirs();
        CountDownLatch done = new CountDownLatch(1);
        Platform.startup(() -> {
            try {
                Gate g = new Gate(GateShots.class.getResource("/companion/icon-256.png"));
                StackPane root = new StackPane(g);
                Scene scene = new Scene(root, 400, 640);
                scene.getStylesheets().add(GateShots.class.getResource("/gearth/ui/themes/G-Earth_Dark/styling.css").toExternalForm());
                scene.getStylesheets().add(GateShots.class.getResource("/gbuild/styles.css").toExternalForm());
                Stage st = new Stage();
                st.setScene(scene);
                st.setX(-4000);
                st.show();
                gbuild.ui.Motion.setOn(false);              // the stages at rest
                for (Engine.Status s : new Engine.Status[]{Engine.Status.WAITING, Engine.Status.JOINING, Engine.Status.NO_PERMISSION}) {
                    g.status(s);
                    shot(scene, out, "gate-" + s.name().toLowerCase());
                }
                gbuild.ui.Motion.setOn(true);
                g.status(Engine.Status.CONNECTED);
                g.welcome("Jogador", () -> { });
                java.lang.reflect.Field f = Gate.class.getDeclaredField("entrance");
                f.setAccessible(true);
                javafx.animation.Animation a = (javafx.animation.Animation) f.get(g);
                for (int ms : new int[]{550, 1000, 1350, 1900, 2500}) {
                    a.pause();
                    a.jumpTo(Duration.millis(ms));
                    shot(scene, out, "gate-welcome-" + ms);
                }
            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                done.countDown();
            }
        });
        done.await();
        Platform.exit();
    }

    private static void shot(Scene scene, File out, String name) throws Exception {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        ImageIO.write(SwingFXUtils.fromFXImage(scene.snapshot(null), null), "png", new File(out, name + ".png"));
    }
}
