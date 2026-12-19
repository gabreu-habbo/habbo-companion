package gbuild.keys;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KeyMapTest {

    @Test
    void startsWithTheUsualKeys() {
        KeyMap k = KeyMap.defaults();
        assertEquals(KeyMap.Action.MAIN, k.action("Enter", false, false, false));
        assertEquals(KeyMap.Action.UNDO, k.action("Z", true, false, false));
        assertNull(k.action("Z", false, false, false));
        assertEquals(KeyMap.Action.UP, k.action("Add", false, false, false));
        assertEquals(KeyMap.Action.TURN, k.action("R", false, false, false));
        assertNull(k.key(KeyMap.Action.STEP));
        assertEquals(7, KeyMap.Action.values().length);
    }

    @Test
    void savesAndReadsBack() {
        KeyMap k = KeyMap.defaults();
        k.set(KeyMap.Action.TURN, KeyMap.Key.parse("Shift+T"));
        KeyMap back = KeyMap.load(k.save());
        assertEquals(KeyMap.Action.TURN, back.action("T", false, true, false));
        assertNull(back.action("R", false, false, false));
        assertEquals(1, back.changed());
    }

    @Test
    void aKeyBelongsToOneActionOnly() {
        KeyMap k = KeyMap.defaults();
        k.set(KeyMap.Action.STEP, KeyMap.Key.parse("R"));
        assertEquals(KeyMap.Action.STEP, k.action("R", false, false, false));
        assertNull(k.key(KeyMap.Action.TURN));
    }

    @Test
    void garbageFallsBackToTheUsualKeys() {
        KeyMap k = KeyMap.load("MAIN=;NOPE=Q;UNDO");
        assertEquals(KeyMap.Action.MAIN, k.action("Enter", false, false, false));
        assertEquals(0, k.changed());
        assertEquals(0, KeyMap.load(null).changed());
    }

    @Test
    void namesForTheScreen() {
        assertEquals("Ctrl + Z", KeyMap.Key.parse("Ctrl+Z").label());
        assertEquals("+", KeyMap.Key.parse("Add").label());
        assertEquals("−", KeyMap.Key.parse("Subtract").label());
        assertEquals("nenhum", KeyMap.label(null));
    }

    @Test
    void restoreGoesBackToTheUsualKeys() {
        KeyMap k = KeyMap.defaults();
        k.set(KeyMap.Action.MAIN, KeyMap.Key.parse("Space"));
        k.reset();
        assertEquals(KeyMap.Action.MAIN, k.action("Enter", false, false, false));
        assertEquals(0, k.changed());
    }
}
