package gbuild.character;

import gearth.protocol.HPacket;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CharacterPacketsTest {

    @Test
    void whoIAmComesFromUserObject() {
        HPacket p = new HPacket(1264);
        p.appendInt(77); p.appendString("Eu"); p.appendString("hr-1-1"); p.appendString("F"); p.appendString("meu lema");
        People people = new People();
        CharacterPackets.userObject(p, people);
        assertEquals("Eu", people.myName());
        assertEquals(new Look("", "F", "hr-1-1"), people.myLook());
        assertEquals("meu lema", people.myMotto());
    }

    @Test
    void myNewLookComesFromFigureUpdate() {
        People people = new People();
        people.me(77, "Eu", "hr-1-1", "M", "");
        HPacket p = new HPacket(3830);
        p.appendString("hr-2-2"); p.appendString("F");
        CharacterPackets.figureUpdate(p, people);
        assertEquals(new Look("", "F", "hr-2-2"), people.myLook());
    }

    @Test
    void someoneChangingLookOrLeaving() {
        People people = new People();
        people.me(77, "Eu", "hr-1-1", "M", "");
        people.entered(List.of(new People.Person(3, 12, "Outro", "hr-2-2", "F", "x")));
        HPacket change = new HPacket(537);
        change.appendInt(3); change.appendString("hr-9-9"); change.appendString("M"); change.appendString("lema"); change.appendInt(100);
        CharacterPackets.userChange(change, people);
        assertEquals("hr-9-9", people.others().get(0).figure());
        HPacket gone = new HPacket(2392);
        gone.appendString("3");
        CharacterPackets.userRemove(gone, people);
        assertTrue(people.others().isEmpty());
    }

    @Test
    void brokenPacketsAreIgnored() {
        People people = new People();
        CharacterPackets.userObject(new HPacket(1264), people);
        CharacterPackets.userChange(new HPacket(537), people);
        CharacterPackets.userRemove(new HPacket(2392), people);
        assertFalse(people.known());
    }
}
