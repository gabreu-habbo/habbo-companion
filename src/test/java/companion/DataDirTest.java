package companion;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DataDirTest {

    @Test
    void theInstalledAppKeepsUserDataInAppData() {
        assertEquals("C:\\Users\\Ana\\AppData\\Roaming\\Habbo Companion",
                DataDir.forInstalled("C:\\Program Files\\Habbo Companion\\Habbo Companion.exe", "C:\\Users\\Ana\\AppData\\Roaming"));
    }

    @Test
    void theDevelopmentRunIsNotTheInstalledApp() {
        assertNull(DataDir.forInstalled(null, "C:\\Users\\Ana\\AppData\\Roaming"));
        assertNull(DataDir.forInstalled("C:\\x\\Habbo Companion.exe", null));
    }
}
