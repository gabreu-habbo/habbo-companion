package companion.engine;

import gearth.protocol.HMessage;

/**
 * Tools may only talk to the server after the hotel has accepted the login. A packet sent while the client is
 * still doing its encrypted handshake makes the server drop the player ("Você saiu do Hotel").
 */
final class LoginGate {

    private boolean armed;

    /** A new connection: wait for its login. */
    synchronized void reset() { armed = true; }

    /** Opens it without the packet (names unknown): true if it was still waiting. */
    synchronized boolean force() {
        boolean was = armed;
        armed = false;
        return was;
    }

    /** True exactly once: for the server's "login accepted" packet of this connection. */
    synchronized boolean passes(HMessage.Direction to, String name) {
        if (!armed || to != HMessage.Direction.TOCLIENT || name == null || !name.startsWith("AuthenticationOK")) return false;
        armed = false;
        return true;
    }
}
