package companion.engine;

import gearth.app.services.extension_handler.ExtensionHandler;
import gearth.protocol.HMessage;
import gearth.protocol.HPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ExtensionHandlerTest {

    static HMessage msg(HMessage.Direction d) { return new HMessage(new HPacket(1000), d, 0); }

    @Test
    void aToolThatBreaksNeverHoldsThePacketBack() {
        List<Throwable> errors = new ArrayList<>();
        List<HMessage> passed = new ArrayList<>();
        ExtensionHandler h = new ExtensionHandler(m -> { throw new IllegalStateException("bug in a tool"); }, errors::add);
        HMessage m = msg(HMessage.Direction.TOCLIENT);
        h.handle(m, passed::add);
        assertEquals(List.of(m), passed);
        assertEquals(1, errors.size());
    }

    @Test
    void toolsSeeOnePacketAtATimeLikeUnderGEarth() throws Exception {
        AtomicInteger inside = new AtomicInteger(), most = new AtomicInteger();
        ExtensionHandler h = new ExtensionHandler(m -> {
            most.accumulateAndGet(inside.incrementAndGet(), Math::max);
            try { Thread.sleep(2); } catch (InterruptedException ignored) { }
            inside.decrementAndGet();
        }, e -> { });
        CountDownLatch done = new CountDownLatch(2);
        for (HMessage.Direction d : HMessage.Direction.values())
            new Thread(() -> { for (int i = 0; i < 50; i++) h.handle(msg(d), x -> { }); done.countDown(); }).start();
        assertTrue(done.await(20, java.util.concurrent.TimeUnit.SECONDS));
        assertEquals(1, most.get());
    }
}
