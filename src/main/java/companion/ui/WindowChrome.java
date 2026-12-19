package companion.ui;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Dresses a window in the app's look: the tile icon, and on Windows a title bar in the app's own ground color
 * (Windows 11 draws the caption in any color; Windows 10 gets its dark caption). Anything Windows refuses is skipped.
 */
public final class WindowChrome {

    static final String GROUND = "#16171b", TEXT = "#eceef2", EDGE = "#262930";
    private static final int DARK_MODE = 20, BORDER_COLOR = 34, CAPTION_COLOR = 35, TEXT_COLOR = 36;
    private static final List<Image> ICONS = load();

    private WindowChrome() { }

    interface Dwm extends StdCallLibrary {
        int DwmSetWindowAttribute(WinDef.HWND hwnd, int attribute, IntByReference value, int size);
    }

    /** Windows takes colors as 0x00BBGGRR. */
    static int colorRef(String hex) {
        int rgb = Integer.parseInt(hex.substring(1), 16);
        return ((rgb & 0xff) << 16) | (rgb & 0xff00) | ((rgb >> 16) & 0xff);
    }

    /** Call once the window is showing. */
    public static void dress(Stage stage) {
        if (stage.getIcons().isEmpty()) stage.getIcons().setAll(ICONS);
        if (!System.getProperty("os.name", "").startsWith("Windows")) return;
        String title = stage.getTitle();
        try {
            // several windows share the app's title: a unique one for a moment finds this one
            String mark = "hc-" + UUID.randomUUID();
            stage.setTitle(mark);
            WinDef.HWND hwnd = User32.INSTANCE.FindWindow(null, mark);
            stage.setTitle(title);
            if (hwnd == null) return;
            Dwm dwm = Native.load("dwmapi", Dwm.class);
            set(dwm, hwnd, DARK_MODE, 1);
            set(dwm, hwnd, CAPTION_COLOR, colorRef(GROUND));
            set(dwm, hwnd, TEXT_COLOR, colorRef(TEXT));
            set(dwm, hwnd, BORDER_COLOR, colorRef(EDGE));
        } catch (Throwable e) {
            stage.setTitle(title);          // no dwmapi or JNA: the plain title bar stays
        }
    }

    private static void set(Dwm dwm, WinDef.HWND hwnd, int attribute, int value) {
        dwm.DwmSetWindowAttribute(hwnd, attribute, new IntByReference(value), 4);
    }

    private static List<Image> load() {
        List<Image> icons = new ArrayList<>();
        for (int size : new int[] {16, 24, 32, 48, 64, 256}) {
            try (InputStream in = WindowChrome.class.getResourceAsStream("/companion/icon-" + size + ".png")) {
                if (in != null) icons.add(new Image(in));
            } catch (Exception ignored) {
                // a missing size: Windows scales another
            }
        }
        return icons;
    }
}
