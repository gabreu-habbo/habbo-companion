package gbuild.profile;

import gearth.protocol.HPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProfileTest {

    @Test
    void userObjectGivesNameAndLook() {
        HPacket p = new HPacket(1);
        p.appendInt(42); p.appendString("Gabi"); p.appendString("hd-180-1.ch-210-66"); p.appendString("M"); p.appendString("oi");
        Profile.User u = Profile.user(p);
        assertEquals("Gabi", u.name());
        assertEquals("hd-180-1.ch-210-66", u.figure());
        assertEquals(0, p.getReadIndex() - 6);   // read index put back for the others
    }

    @Test
    void guestRoomResultGivesTheRoomName() {
        HPacket p = new HPacket(2);
        p.appendBoolean(true); p.appendInt(777); p.appendString("Casa de Wired"); p.appendInt(42); p.appendString("Gabi");
        assertEquals(new Profile.Room(777, "Casa de Wired"), Profile.room(p));
    }

    @Test
    void headUrlAsksOnlyForTheHeadTurnedDiagonallyFromTheHotelPlayedOn() {
        String u = Profile.headUrl("hd-180-1.ch-210-66", "game-br.habbo.com");
        assertTrue(u.startsWith("https://www.habbo.com.br/habbo-imaging/avatarimage?figure=hd-180-1.ch-210-66"), u);
        assertTrue(u.contains("headonly=1"));
        assertTrue(u.contains("direction=2&head_direction=2"), u);
        assertTrue(Profile.headUrl("x", "game-us.habbo.com").startsWith("https://www.habbo.com/"));
        assertTrue(Profile.headUrl("x", "game-tr.habbo.com").startsWith("https://www.habbo.com.tr/"));
        assertTrue(Profile.headUrl("x", "game-de.habbo.com").startsWith("https://www.habbo.de/"));
        assertTrue(Profile.headUrl("x", null).startsWith("https://www.habbo.com/"));
    }

    @Test
    void opaqueBoundsFindTheDrawingInsideTheEmptyMargin() {
        int w = 5, h = 4;
        int[] argb = new int[w * h];
        argb[1 * w + 2] = 0xff000000;
        argb[2 * w + 3] = 0x80ffffff;
        assertArrayEquals(new int[]{2, 1, 2, 2}, Profile.opaqueBounds(argb, w, h));
        assertNull(Profile.opaqueBounds(new int[w * h], w, h));
    }

    @Test
    void brokenPacketsGiveNothing() {
        assertNull(Profile.user(new HPacket(1)));
        assertNull(Profile.room(new HPacket(2)));
    }

    @Test
    void theHeadSpinsThroughAllEightDirectionsStartingFromTheDiagonal() {
        assertArrayEquals(new int[]{2, 3, 4, 5, 6, 7, 0, 1}, Profile.SPIN);
        assertTrue(Profile.headUrl("x", "game-br.habbo.com", 5).contains("direction=5&head_direction=5"));
        assertEquals(Profile.headUrl("x", "game-br.habbo.com", 2), Profile.headUrl("x", "game-br.habbo.com"));
    }

    @Test
    void bodyUrlAsksForTheWholeAvatarFromTheHotelPlayedOn() {
        String u = Profile.bodyUrl("hd-180-1.ch-210-66", "game-br.habbo.com", 4);
        assertTrue(u.startsWith("https://www.habbo.com.br/habbo-imaging/avatarimage?figure=hd-180-1.ch-210-66"));
        assertFalse(u.contains("headonly"));
        assertTrue(u.contains("direction=4"));
    }
}
