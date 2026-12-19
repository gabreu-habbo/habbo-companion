package gbuild.character;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class ExtrasTest {

    final List<String> sent = new ArrayList<>();
    final Map<String, String> saved = new HashMap<>();
    final Extras x = new Extras((toServer, name, args) -> { sent.add((toServer ? ">" : "<") + name + " " + List.of(args)); return true; },
            k -> saved.get(k), (k, v) -> saved.put(k, String.valueOf(v)));

    @Test
    void typingAndTurningAreOnlyBlockedWhenAsked() {
        assertFalse(x.blockOutgoing("StartTyping", 0));
        assertFalse(x.blockOutgoing("LookTo", 0));
        x.set(Extras.Option.NO_TYPING, true);
        x.set(Extras.Option.NO_TURN, true);
        assertTrue(x.blockOutgoing("StartTyping", 0));
        assertTrue(x.blockOutgoing("CancelTyping", 0));
        assertTrue(x.blockOutgoing("LookTo", 0));
        assertFalse(x.blockOutgoing("Chat", 0));
    }

    @Test
    void hidesOtherPeoplesBubblesButNotMine() {
        assertFalse(x.blockChat(4, 1));
        x.set(Extras.Option.HIDE_BUBBLES, true);
        assertTrue(x.blockChat(4, 1));
        assertFalse(x.blockChat(1, 1));
    }

    @Test
    void antiAfkSendsOneInvisibleGestureAfterQuietMinutes() {
        x.setAntiAfk(true, 0);
        x.tick(3 * 60_000);
        assertTrue(sent.isEmpty());
        x.tick(4 * 60_000);
        assertEquals(List.of(">AvatarExpression [0]"), sent);
        x.blockOutgoing("MoveAvatar", 5 * 60_000);   // the player walked
        x.tick(8 * 60_000);
        assertEquals(1, sent.size());
    }

    @Test
    void enteringAnotherRoomTurnsAntiAfkOff() {
        x.setAntiAfk(true, 0);
        assertEquals("Não ficar ausente desligou: você trocou de quarto.", x.roomEntered(1000));
        assertFalse(x.antiAfkOn());
        assertNull(x.roomEntered(2000));
    }

    @Test
    void tellsWhoCameInButNotWhoWasAlreadyThere() {
        x.set(Extras.Option.ALERT_ENTRY, true);
        x.roomEntered(10_000);
        assertNull(x.entered(List.of("Ana", "Bia"), 11_000));
        assertEquals("Caio entrou no quarto.", x.entered(List.of("Caio"), 20_000));
        assertEquals("Davi e Eva entraram no quarto.", x.entered(List.of("Davi", "Eva"), 21_000));
        x.set(Extras.Option.ALERT_ENTRY, false);
        assertNull(x.entered(List.of("Fábio"), 30_000));
    }

    @Test
    void remembersTheDanceToPutItBackInTheNextRoom() {
        assertEquals(0, x.danceToKeep());
        x.danced(2);
        assertEquals(0, x.danceToKeep());
        x.set(Extras.Option.KEEP_DANCE, true);
        assertEquals(2, x.danceToKeep());
        x.danced(0);
        assertEquals(0, x.danceToKeep());
    }

    @Test
    void optionsAreSaved() {
        x.set(Extras.Option.HIDE_BUBBLES, true);
        x.nextInterval();
        Extras back = new Extras((t, n, a) -> true, k -> saved.get(k), (k, v) -> saved.put(k, String.valueOf(v)));
        assertTrue(back.on(Extras.Option.HIDE_BUBBLES));
        assertEquals(8, back.minutes());
        assertFalse(back.antiAfkOn());   // never starts on by itself
    }

    @Test
    void clickThroughTellsOnlyTheClient() {
        x.set(Extras.Option.CLICK_THROUGH, true);
        assertEquals(List.of("<YouArePlayingGame [true]"), sent);
        x.set(Extras.Option.CLICK_THROUGH, false);
        assertEquals("<YouArePlayingGame [false]", sent.get(1));
    }
}
