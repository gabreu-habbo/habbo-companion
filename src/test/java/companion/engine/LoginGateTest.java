package companion.engine;

import org.junit.jupiter.api.Test;

import static gearth.protocol.HMessage.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

class LoginGateTest {

    @Test
    void toolsHearOfTheGameOnlyOnceTheLoginIsAccepted() {
        LoginGate g = new LoginGate();
        g.reset();
        assertFalse(g.passes(TOSERVER, "SSOTicket"));
        assertFalse(g.passes(TOCLIENT, "CompleteDiffieHandshakeEvent"));
        assertTrue(g.passes(TOCLIENT, "AuthenticationOKMessageEvent"));
        assertFalse(g.passes(TOCLIENT, "AuthenticationOKMessageEvent"), "opens once per connection");
    }

    @Test
    void theOtherNameListWorksToo() {
        LoginGate g = new LoginGate();
        g.reset();
        assertTrue(g.passes(TOCLIENT, "AuthenticationOK"));
    }

    @Test
    void theClientSayingItNeverCounts() {
        LoginGate g = new LoginGate();
        g.reset();
        assertFalse(g.passes(TOSERVER, "AuthenticationOK"));
    }

    @Test
    void closedUntilAConnectionStarts() {
        assertFalse(new LoginGate().passes(TOCLIENT, "AuthenticationOK"));
    }
}
