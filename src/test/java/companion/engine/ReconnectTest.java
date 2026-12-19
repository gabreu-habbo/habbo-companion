package companion.engine;

import gearth.app.protocol.connection.HState;
import org.junit.jupiter.api.Test;

import static gearth.app.protocol.connection.HState.*;
import static org.junit.jupiter.api.Assertions.*;

class ReconnectTest {

    static Reconnect.Step after(Reconnect r, HState... states) {
        Reconnect.Step last = Reconnect.Step.NOTHING;
        HState was = NOT_CONNECTED;
        for (HState s : states) { last = r.changed(was, s); was = s; }
        return last;
    }

    @Test
    void closingTheGameWaitsForItAgain() {
        Reconnect r = new Reconnect();
        assertEquals(Reconnect.Step.RESTART, after(r, PREPARING, PREPARED, WAITING_FOR_CLIENT, CONNECTED, NOT_CONNECTED));
    }

    @Test
    void failingBeforeWaitingIsReportedOnceNotRetriedForever() {
        Reconnect r = new Reconnect();
        assertEquals(Reconnect.Step.GIVE_UP, after(r, PREPARING, PREPARED, NOT_CONNECTED));
    }

    @Test
    void closingTheAppNeverRestarts() {
        Reconnect r = new Reconnect();
        after(r, PREPARING, PREPARED, WAITING_FOR_CLIENT, CONNECTED);
        r.closing();
        assertEquals(Reconnect.Step.NOTHING, after(r, ABORTING, NOT_CONNECTED));
    }

    @Test
    void aNewRunStartsFresh() {
        Reconnect r = new Reconnect();
        after(r, PREPARING, PREPARED, WAITING_FOR_CLIENT, CONNECTED, NOT_CONNECTED);
        r.starting();
        assertEquals(Reconnect.Step.GIVE_UP, after(r, PREPARING, NOT_CONNECTED));
    }
}
