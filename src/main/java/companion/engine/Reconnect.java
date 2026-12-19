package companion.engine;

import gearth.app.protocol.connection.HState;

/** When the connection ends: wait for the game again, or stop because it can never work (no hosts permission). */
final class Reconnect {

    enum Step { NOTHING, RESTART, GIVE_UP }

    private boolean reachedGame, closing;

    void starting() { reachedGame = false; closing = false; }

    void closing() { closing = true; }

    Step changed(HState was, HState now) {
        if (now == HState.WAITING_FOR_CLIENT || now == HState.CONNECTED) reachedGame = true;
        if (now != HState.NOT_CONNECTED || was == HState.NOT_CONNECTED || closing) return Step.NOTHING;
        return reachedGame ? Step.RESTART : Step.GIVE_UP;
    }
}
