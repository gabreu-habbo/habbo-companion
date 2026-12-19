/*
 * Replaces G-Earth's TitleBarAlert inside Habbo Companion.
 * G-Earth: Copyright (c) 2018 sirjonasxx, MIT License (see licenses/G-Earth-LICENSE.txt).
 *
 * The engine shows its warnings (hosts file, decryption) through this. G-Earth's version hangs them on the G-Earth
 * window and breaks when that window does not exist; here they hang on ours and are always written to the log.
 */
package gearth.app.ui.titlebar;

import companion.ui.Alerts;
import gearth.ui.titlebar.TitleBarController;
import javafx.scene.control.Alert;

public class TitleBarAlert {
    public static TitleBarController create(Alert alert) {
        return Alerts.wrap(alert);
    }
}
