package gbuild.character;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CharacterActionsTest {

    final List<String> sent = new ArrayList<>();
    long now = 10_000;
    final People people = new People();
    final CharacterActions act = new CharacterActions(people, (toServer, name, args) -> {
        sent.add((toServer ? "S " : "C ") + name + " " + Arrays.toString(args));
        return true;
    }, () -> now);

    void inRoom() {
        people.me(77, "Eu", "hr-1-1", "M", "lema");
        people.entered(List.of(new People.Person(5, 77, "Eu", "hr-1-1", "M", "lema")));
    }

    @Test
    void wearingALookSendsWhatTheWardrobeSends() {
        assertEquals(CharacterActions.Result.SENT, act.wear(new Look("x", "F", "hr-9-9")));
        assertEquals(List.of("S UpdateFigureData [F, hr-9-9]"), sent);
    }

    @Test
    void oneClickIsOneActionAndFastClicksAreRefused() {
        inRoom();
        assertEquals(CharacterActions.Result.SENT, act.dance(1));
        now += 300;
        assertEquals(CharacterActions.Result.TOO_FAST, act.dance(2));
        now += 1000;
        assertEquals(CharacterActions.Result.SENT, act.sign(3));
        assertEquals(List.of("S Dance [1]", "S Sign [3]"), sent);
    }

    @Test
    void roomActionsNeedARoom() {
        assertEquals(CharacterActions.Result.NOT_IN_ROOM, act.dance(1));
        assertEquals(CharacterActions.Result.NOT_IN_ROOM, act.sit(true));
        assertTrue(sent.isEmpty());
    }

    @Test
    void onlyTheGamesOwnValuesAreSent() {
        inRoom();
        assertEquals(CharacterActions.Result.INVALID, act.dance(5));
        assertEquals(CharacterActions.Result.INVALID, act.sign(18));
        assertEquals(CharacterActions.Result.INVALID, act.expression(9));
        assertTrue(sent.isEmpty());
    }

    @Test
    void mottoIsCutToTheGamesLimit() {
        act.motto("a".repeat(60));
        assertEquals(List.of("S ChangeMotto [" + "a".repeat(CharacterActions.MOTTO_MAX) + "]"), sent);
    }

    @Test
    void tryingOnIsOnlyOnMyScreenAndUndone() {
        inRoom();
        assertEquals(CharacterActions.Result.SENT, act.tryOn(new Look("x", "F", "hr-9-9")));
        assertTrue(act.tryingOn());
        assertEquals(CharacterActions.Result.SENT, act.stopTryingOn());
        assertFalse(act.tryingOn());
        assertEquals(List.of("C UserChange [5, hr-9-9, F, lema, 0]", "C UserChange [5, hr-1-1, M, lema, 0]"), sent);
    }

    @Test
    void sitAndStand() {
        inRoom();
        act.sit(true);
        now += 2000;
        act.sit(false);
        assertEquals(List.of("S ChangePosture [1]", "S ChangePosture [0]"), sent);
    }
}
