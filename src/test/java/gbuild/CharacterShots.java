package gbuild;

import gbuild.character.People;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.CountDownLatch;

/** Not a test: the Personagem screens with sample people, pictures from habbo.com.br. Run: CharacterShots OUTDIR */
public class CharacterShots {

    public static void main(String[] args) throws Exception {
        File out = new File(args[0]);
        out.mkdirs();
        Platform.startup(() -> { });
        Object[] keep = new Object[2];
        CountDownLatch built = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                FXMLLoader l = new FXMLLoader(CharacterShots.class.getResource("/gbuild/gbuild.fxml"));
                Parent root = l.load();
                GBuild ui = l.getController();
                gbuild.ui.Motion.setOn(false);              // pictures of the screens at rest
                Scene scene = new Scene(root);
                scene.getStylesheets().add(CharacterShots.class.getResource("/gearth/ui/themes/G-Earth_Dark/styling.css").toExternalForm());
                scene.getStylesheets().add(CharacterShots.class.getResource("/gbuild/styles.css").toExternalForm());
                Stage st = new Stage();
                st.setScene(scene);
                st.setX(-4000);
                st.show();
                Field hh = GBuild.class.getDeclaredField("hotelHost");
                hh.setAccessible(true);
                hh.set(ui, "game-br.habbo.com");
                ((javafx.scene.control.Label) UiShots.get(ui, "userName")).setText("Jogador");
                ui.people.me(77, "Jogador", "hr-115-42.hd-195-19.ch-3030-82.lg-275-1408.sh-295-62", "M", "construindo coisas");
                ui.people.entered(List.of(
                        new People.Person(1, 77, "Jogador", "hr-115-42.hd-195-19.ch-3030-82.lg-275-1408.sh-295-62", "M", "construindo coisas"),
                        new People.Person(2, 12, "Amiga", "hr-515-45.hd-600-1.ch-635-73.lg-700-82.sh-735-68", "F", "oi oi"),
                        new People.Person(3, 13, "Visitante", "hr-893-31.hd-180-2.ch-215-1408.lg-285-82.sh-290-62", "M", "")));
                keep[0] = st;
                keep[1] = ui;
            } catch (Exception e) { e.printStackTrace(); }
            built.countDown();
        });
        built.await();
        Method show = GBuild.class.getDeclaredMethod("show", GBuild.Screen.class);
        show.setAccessible(true);
        for (GBuild.Screen s : List.of(GBuild.Screen.VISUAL, GBuild.Screen.ACOES, GBuild.Screen.QUARTO)) {
            CountDownLatch shown = new CountDownLatch(1);
            Platform.runLater(() -> { try { show.invoke(keep[1], s); } catch (Exception e) { e.printStackTrace(); } shown.countDown(); });
            shown.await();
            Thread.sleep(6000);
            CountDownLatch shot = new CountDownLatch(1);
            Platform.runLater(() -> { try { UiShots.shot((Stage) keep[0], out, "personagem-" + s.name().toLowerCase()); } catch (Exception e) { e.printStackTrace(); } shot.countDown(); });
            shot.await();
        }
        CountDownLatch notes = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                Method log = GBuild.class.getDeclaredMethod("log", String.class);
                log.setAccessible(true);
                log.invoke(keep[1], "O Habbo abriu: esperando o login terminar...");
                log.invoke(keep[1], "Conectado ao Habbo. Entre num quarto.");
                log.invoke(keep[1], "Look \"Festa\" salvo.");
                log.invoke(keep[1], "Uma ação por segundo: espere um instante.");
                log.invoke(keep[1], "O jogo não aceitou agora. Tente de novo.");
                UiShots.shot((Stage) keep[0], out, "avisos-fechado");
                gbuild.ui.NoticeBar bar = (gbuild.ui.NoticeBar) UiShots.get(keep[1], "notices");
                javafx.scene.control.ToggleButton t = (javafx.scene.control.ToggleButton)
                        ((javafx.scene.layout.StackPane) bar.button()).getChildren().get(0);
                t.fire();
                ((Stage) keep[0]).sizeToScene();
            } catch (Exception e) { e.printStackTrace(); }
            notes.countDown();
        });
        notes.await();
        Thread.sleep(500);
        CountDownLatch last = new CountDownLatch(1);
        Platform.runLater(() -> { try { UiShots.shot((Stage) keep[0], out, "avisos-registro"); } catch (Exception e) { e.printStackTrace(); } last.countDown(); });
        last.await();
        Platform.exit();
    }
}
