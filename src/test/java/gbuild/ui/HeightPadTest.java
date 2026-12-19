package gbuild.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HeightPadTest {
    @Test
    void readsTypedStepWithCommaOrDot() {
        assertEquals(5, HeightPad.parseHundredths("0,05", 0.1));
        assertEquals(125, HeightPad.parseHundredths("1.25", 0.1));
    }

    @Test
    void fallsBackAndClamps() {
        assertEquals(10, HeightPad.parseHundredths("abc", 0.1));
        assertEquals(1, HeightPad.parseHundredths("0", 0.1));
        assertEquals(1000, HeightPad.parseHundredths("99", 0.1));
    }
}
