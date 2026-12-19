package extension.tools;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PresetHostTest {

    @Test
    void withoutChatCommandsNoChatOrAvatarHooks() {
        FakePresetHost h = new FakePresetHost();
        h.chatCommands = false;
        new GPresetImporter(h);
        new GPresetExporter(h);
        assertFalse(h.intercepts.contains("TOSERVER Chat"), h.intercepts.toString());
        assertFalse(h.intercepts.contains("TOSERVER MoveAvatar"), h.intercepts.toString());
        assertTrue(h.intercepts.contains("TOCLIENT ObjectAdd"), h.intercepts.toString());
    }

    @Test
    void gpresetsStillGetsChatCommands() {
        FakePresetHost h = new FakePresetHost();
        new GPresetImporter(h);
        assertTrue(h.intercepts.contains("TOSERVER Chat"));
        assertTrue(h.intercepts.contains("TOSERVER MoveAvatar"));
    }
}
