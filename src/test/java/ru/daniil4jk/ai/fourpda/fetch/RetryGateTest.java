package ru.daniil4jk.ai.fourpda.fetch;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetryGateTest {

    @Test
    void liftsTheBarrierAfterRetryAfter() {
        RetryGate gate = new RetryGate(Duration.ofSeconds(10));
        gate.blockFor(1, "429 retry-after 1 s");

        long started = System.currentTimeMillis();
        assertTrue(gate.awaitPass());
        long waited = System.currentTimeMillis() - started;

        assertTrue(waited >= 900, "waited " + waited + " ms");
        assertTrue(waited < 5000, "waited " + waited + " ms");
        assertEquals("", gate.note());
    }

    @Test
    void doesNotSleepLongerThanMaxWait() {
        RetryGate gate = new RetryGate(Duration.ofSeconds(1));
        gate.blockFor(3600, "429 retry-after 3600 s");

        long started = System.currentTimeMillis();
        assertFalse(gate.awaitPass());
        assertTrue(System.currentTimeMillis() - started < 500, "must return fast");
        assertTrue(gate.note().contains("3600"));
    }

    @Test
    void holdsEveryWorkerOnTheSameDeadline() throws Exception {
        RetryGate gate = new RetryGate(Duration.ofSeconds(10));
        gate.blockFor(1, "429 retry-after 1 s");
        List<Long> released = new CopyOnWriteArrayList<>();

        Thread first = new Thread(() -> {
            gate.awaitPass();
            released.add(System.currentTimeMillis());
        });
        Thread second = new Thread(() -> {
            gate.awaitPass();
            released.add(System.currentTimeMillis());
        });
        long started = System.currentTimeMillis();
        first.start();
        second.start();
        first.join();
        second.join();

        assertEquals(2, released.size());
        for (long at : released) {
            assertTrue(at - started >= 900, "released too early");
        }
    }
}
