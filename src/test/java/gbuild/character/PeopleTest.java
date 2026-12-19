package gbuild.character;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PeopleTest {

    @Test
    void iAmFoundInTheRoomByMyId() {
        People p = new People();
        p.me(77, "Eu", "hr-1-1", "M", "oi");
        p.entered(List.of(new People.Person(3, 12, "Outro", "hr-2-2", "F", "x"), new People.Person(5, 77, "Eu", "hr-1-1", "M", "oi")));
        assertEquals(5, p.myIndex());
        assertEquals(List.of("Outro"), p.others().stream().map(People.Person::name).toList());
    }

    @Test
    void lookChangesAreFollowed() {
        People p = new People();
        p.me(77, "Eu", "hr-1-1", "M", "oi");
        p.entered(List.of(new People.Person(5, 77, "Eu", "hr-1-1", "M", "oi"), new People.Person(3, 12, "Outro", "hr-2-2", "F", "x")));
        p.changed(3, "hr-9-9", "F", "novo lema");
        assertEquals("hr-9-9", p.others().get(0).figure());
        assertEquals("novo lema", p.others().get(0).motto());
        p.changed(5, "hr-8-8", "M", "meu lema");
        assertEquals(new Look("", "M", "hr-8-8"), p.myLook());
        assertEquals("meu lema", p.myMotto());
    }

    @Test
    void leavingAndChangingRoomEmptyTheList() {
        People p = new People();
        p.me(77, "Eu", "hr-1-1", "M", "");
        p.entered(List.of(new People.Person(3, 12, "Outro", "hr-2-2", "F", "x"), new People.Person(4, 13, "Mais", "hr-2-2", "F", "x")));
        p.left(3);
        assertEquals(List.of("Mais"), p.others().stream().map(People.Person::name).toList());
        p.roomChanged();
        assertTrue(p.others().isEmpty());
        assertEquals(-1, p.myIndex());
    }

    @Test
    void myOwnLookUpdateNeedsNoRoom() {
        People p = new People();
        p.me(77, "Eu", "hr-1-1", "M", "");
        p.myFigure("hr-5-5", "F");
        assertEquals(new Look("", "F", "hr-5-5"), p.myLook());
    }
}
