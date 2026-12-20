package gbuild;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;

/**
 * Not a test: draws the real window off screen, one PNG per screen, to look at the layout without the game.
 * Run: java -cp out/test-classes;out/classes;libs gbuild.UiShots OUTDIR [PRESET]
 */
public class UiShots {

    public static void main(String[] args) throws Exception {
        File out = new File(args[0]);
        out.mkdirs();
        String preset = args.length > 1 ? args[1] : null;
        CountDownLatch done = new CountDownLatch(1);
        Platform.startup(() -> {
            try {
                FXMLLoader l = new FXMLLoader(UiShots.class.getResource("/gbuild/gbuild.fxml"));
                Parent root = l.load();
                GBuild ui = l.getController();
                gbuild.ui.Motion.setOn(false);              // pictures of the screens at rest
                Scene scene = new Scene(root);
                scene.getStylesheets().add(UiShots.class.getResource("/gearth/ui/themes/G-Earth_Dark/styling.css").toExternalForm());
                scene.getStylesheets().add(UiShots.class.getResource("/gbuild/styles.css").toExternalForm());
                Stage st = new Stage();
                st.setScene(scene);
                st.setX(-4000);
                st.show();
                ((javafx.scene.control.Label) get(ui, "userName")).setText("Jogador");
                Method show = GBuild.class.getDeclaredMethod("show", GBuild.Screen.class);
                show.setAccessible(true);
                for (GBuild.Screen s : GBuild.Screen.values()) {
                    show.invoke(ui, s);
                    if (s == GBuild.Screen.IMPORTAR && preset != null) {
                        Method load = GBuild.class.getDeclaredMethod("loadPreset", String.class);
                        load.setAccessible(true);
                        load.invoke(ui, preset);
                    }
                    shot(st, out, s.name().toLowerCase());
                }
                show.invoke(ui, GBuild.Screen.MOVER);
                ((javafx.scene.control.ToggleButton) get(ui, "hideBtn")).setSelected(true);
                ((javafx.scene.control.Button) get(ui, "showHidden")).setVisible(true);
                smallShot(st, out, "ocultar", 400, 520);
                ((javafx.scene.control.ToggleButton) get(ui, "hideBtn")).setSelected(false);
                ((javafx.scene.control.Button) get(ui, "showHidden")).setVisible(false);
                show.invoke(ui, GBuild.Screen.EXPORTAR);
                ((javafx.scene.control.ToggleButton) get(ui, "pickRoom")).setSelected(true);
                shot(st, out, "exportar-quarto");
                ((javafx.scene.control.ToggleButton) get(ui, "gear")).fire();
                shot(st, out, "config");
                Field open = GBuild.class.getDeclaredField("entradaOpen");
                open.setAccessible(true);
                open.set(ui, true);
                Method render = GBuild.class.getDeclaredMethod("render");
                render.setAccessible(true);
                render.invoke(ui);
                shot(st, out, "config-entrada");
                open.set(ui, false);
                ((javafx.scene.control.ToggleButton) get(ui, "gear")).fire();
                show.invoke(ui, GBuild.Screen.MOVER);
                gbuild.ui.NoticeBar bar = (gbuild.ui.NoticeBar) get(ui, "notices");
                String[][] samples = {{"aviso-prompt", "Clique nos mobis no quarto."}, {"aviso-ok", "Alocado: 6 mobi(s)."},
                        {"aviso-warn", "Escolha os mobis primeiro."}, {"aviso-error", "Não deu para importar: sem acesso."},
                        {"aviso-info", "Seleção mantida depois de Alocar."}};
                for (GBuild.Screen sc : new GBuild.Screen[]{GBuild.Screen.VISUAL, GBuild.Screen.MOVER, GBuild.Screen.PAREDE}) {
                    show.invoke(ui, sc);
                    smallShot(st, out, "pequena-" + sc.name().toLowerCase(), 400, 520);
                }
                ((javafx.scene.control.ToggleButton) get(ui, "gear")).fire();
                smallShot(st, out, "pequena-config", 400, 520);
                ((javafx.scene.control.ToggleButton) get(ui, "gear")).fire();
                smallShot(st, out, "pequena-estreita", 380, 520);
                show.invoke(ui, GBuild.Screen.VISUAL);
                smallShot(st, out, "pequena-estreita-personagem", 380, 520);
                show.invoke(ui, GBuild.Screen.MOVER);
                for (String[] n : samples) {
                    bar.say(n[1]);
                    javafx.scene.Node t = st.getScene().getRoot().lookup(".gb-toast");
                    t.setOpacity(1);
                    t.setTranslateY(0);
                    shot(st, out, n[0]);
                }
            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                done.countDown();
            }
        });
        done.await();
        if (args.length > 2 && preset != null) maquete(out, preset, args[2]);
        Platform.exit();
    }

    /** Importar with the furni pictures loaded from Habbo's public files (host like game-br.habbo.com). */
    private static void maquete(File out, String preset, String host) throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        furnidata.FurniDataTools fd = new furnidata.FurniDataTools(host, ready::countDown);
        if (!ready.await(60, java.util.concurrent.TimeUnit.SECONDS)) { System.out.println("furnidata timeout"); return; }
        CountDownLatch built = new CountDownLatch(1);
        Object[] keep = new Object[2];
        Platform.runLater(() -> {
            try {
                FXMLLoader l = new FXMLLoader(UiShots.class.getResource("/gbuild/gbuild.fxml"));
                Parent root = l.load();
                GBuild ui = l.getController();
                gbuild.ui.Motion.setOn(false);              // pictures of the screens at rest
                Scene scene = new Scene(root);
                scene.getStylesheets().add(UiShots.class.getResource("/gearth/ui/themes/G-Earth_Dark/styling.css").toExternalForm());
                scene.getStylesheets().add(UiShots.class.getResource("/gbuild/styles.css").toExternalForm());
                Stage st = new Stage();
                st.setScene(scene);
                st.setX(-4000);
                st.show();
                gbuild.assets.FurniVisuals v = (gbuild.assets.FurniVisuals) get(ui, "visuals");
                v.setData(t -> fd.getFloorItemName(t), c -> { var d = fd.getFloorItemDetails(c); return d == null ? -1 : d.revision; });
                v.prefetch(gbuild.ui.TileMenu.OPTIONS.stream().map(gbuild.ui.TileMenu.Option::cls).filter(java.util.Objects::nonNull).toList());
                ((javafx.scene.control.Label) get(ui, "userName")).setText("Jogador");
                Field hh = GBuild.class.getDeclaredField("hotelHost");
                hh.setAccessible(true);
                hh.set(ui, host);
                Method head = GBuild.class.getDeclaredMethod("showHead", String.class);
                head.setAccessible(true);
                head.invoke(ui, "hr-115-42.hd-195-19.ch-3030-82.lg-275-1408");
                keep[1] = ui;
                Method show = GBuild.class.getDeclaredMethod("show", GBuild.Screen.class);
                show.setAccessible(true);
                show.invoke(ui, GBuild.Screen.IMPORTAR);
                Method load = GBuild.class.getDeclaredMethod("loadPreset", String.class);
                load.setAccessible(true);
                load.invoke(ui, preset);
                keep[0] = st;
            } catch (Exception e) { e.printStackTrace(); }
            built.countDown();
        });
        built.await();
        Thread.sleep(25000);
        CountDownLatch shot = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                Stage st = (Stage) keep[0];
                GBuild ui = (GBuild) keep[1];
                shot(st, out, "importar-maquete");
                Object menu = get(ui, "tileMenu");
                Method toggle = menu.getClass().getDeclaredMethod("toggle");
                toggle.setAccessible(true);
                toggle.invoke(menu);
                Field pf = menu.getClass().getDeclaredField("popup");
                pf.setAccessible(true);
                javafx.stage.Popup pop = (javafx.stage.Popup) pf.get(menu);
                nodeShot(pop.getContent().get(0), out, "lajota");
                pop.hide();
                Object types = get(ui, "typesMenu");
                Method tt = types.getClass().getDeclaredMethod("toggle");
                tt.setAccessible(true);
                tt.invoke(types);
                Field tp = types.getClass().getDeclaredField("popup");
                tp.setAccessible(true);
                javafx.stage.Popup tpop = (javafx.stage.Popup) tp.get(types);
                nodeShot(tpop.getContent().get(0), out, "tipos");
                tpop.hide();
                Field cp = GBuild.class.getDeclaredField("cropPending");
                cp.setAccessible(true);
                cp.set(ui, new gbuild.room.FloorCrop.Result("00", 37));
                Method render = GBuild.class.getDeclaredMethod("render");
                render.setAccessible(true);
                render.invoke(ui);
                shot(st, out, "cortar");
            } catch (Exception e) { e.printStackTrace(); }
            shot.countDown();
        });
        shot.await();
    }

    static Object get(Object o, String name) throws Exception {
        Field f = GBuild.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    private static void nodeShot(javafx.scene.Node n, File dir, String name) throws Exception {
        n.applyCss();
        if (n instanceof Parent p) p.layout();
        javafx.scene.SnapshotParameters p = new javafx.scene.SnapshotParameters();
        p.setTransform(Transform.scale(2, 2));
        p.setFill(javafx.scene.paint.Color.web("#121317"));
        WritableImage img = n.snapshot(p, null);
        int w = (int) img.getWidth(), h = (int) img.getHeight();
        BufferedImage b = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader r = img.getPixelReader();
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) b.setRGB(x, y, r.getArgb(x, y));
        ImageIO.write(b, "png", new File(dir, name + ".png"));
    }

    /** The window as a small screen leaves it (a 1366x768 laptop at 125%): what does not fit must scroll. */
    static void smallShot(Stage st, File dir, String name, double w, double h) throws Exception {
        // an off-screen stage does not take a new size from Windows, so the layout is sized directly
        Parent root = st.getScene().getRoot();
        root.applyCss();
        root.resize(w, h);
        root.layout();
        root.applyCss();
        root.layout();
        javafx.scene.SnapshotParameters p = new javafx.scene.SnapshotParameters();
        p.setTransform(Transform.scale(2, 2));
        WritableImage img = root.snapshot(p, null);
        int iw = (int) img.getWidth(), ih = (int) img.getHeight();
        BufferedImage b = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_ARGB);
        PixelReader r = img.getPixelReader();
        for (int y = 0; y < ih; y++) for (int x = 0; x < iw; x++) b.setRGB(x, y, r.getArgb(x, y));
        ImageIO.write(b, "png", new File(dir, name + ".png"));
    }

    static void shot(Stage st, File dir, String name) throws Exception {
        st.sizeToScene();
        st.getScene().getRoot().applyCss();
        st.getScene().getRoot().layout();
        st.sizeToScene();
        javafx.scene.SnapshotParameters p = new javafx.scene.SnapshotParameters();
        p.setTransform(Transform.scale(2, 2));
        WritableImage img = st.getScene().getRoot().snapshot(p, null);
        int w = (int) img.getWidth(), h = (int) img.getHeight();
        BufferedImage b = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader r = img.getPixelReader();
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) b.setRGB(x, y, r.getArgb(x, y));
        ImageIO.write(b, "png", new File(dir, name + ".png"));
    }
}
