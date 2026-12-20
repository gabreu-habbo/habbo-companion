package gbuild;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NarrowTabsTest {

    @Test
    void theMainTabsKeepTheirIconsWhateverSubTabsTheOpenTabHas() {
        // Build has five sub tabs: they lose their icons, the three main tabs do not
        assertFalse(GBuild.mainTabsNarrow(400));
        assertTrue(GBuild.subTabsNarrow(400, 5));
        assertFalse(GBuild.subTabsNarrow(400, 4));
    }

    @Test
    void aReallyNarrowWindowDropsEveryIcon() {
        assertTrue(GBuild.mainTabsNarrow(300));
        assertTrue(GBuild.subTabsNarrow(300, 4));
    }
}
