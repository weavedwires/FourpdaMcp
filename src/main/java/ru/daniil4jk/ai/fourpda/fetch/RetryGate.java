package ru.daniil4jk.ai.fourpda.fetch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;

/**
 * Shared rate-limit barrier. When any worker gets 429 with Retry-After, the
 * deadline is raised once for the whole pool and every request waits in front
 * of it instead of sleeping on its own. A wait longer than {@code maxWait} is
 * not slept through: requests fail fast with the deadline kept for the note.
 */
public class RetryGate {

    private static final Logger log = LoggerFactory.getLogger(RetryGate.class);

    private final long maxWaitMillis;
    private final Object lock = new Object();
    private long blockedUntil;
    private String reason = "";
    private boolean warned;

    public RetryGate(Duration maxWait) {
        this.maxWaitMillis = maxWait.toMillis();
    }

    public void blockFor(long seconds, String reason) {
        long until = System.currentTimeMillis() + seconds * 1000L;
        synchronized (lock) {
            if (until > blockedUntil) {
                blockedUntil = until;
                this.reason = reason;
                warned = false;
            }
        }
    }

    /** Waits for the barrier; false when the wait is longer than allowed or the thread was interrupted. */
    public boolean awaitPass() {
        while (true) {
            long remaining;
            String currentReason;
            synchronized (lock) {
                remaining = blockedUntil - System.currentTimeMillis();
                currentReason = reason;
            }
            if (remaining <= 0) {
                return true;
            }
            if (remaining > maxWaitMillis) {
                warnOnce(currentReason, remaining);
                return false;
            }
            try {
                Thread.sleep(remaining);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
    }

    public String note() {
        synchronized (lock) {
            long remaining = blockedUntil - System.currentTimeMillis();
            if (remaining <= 0) {
                return "";
            }
            return "rate limited: " + reason + ", " + (remaining / 1000 + 1) + " s left";
        }
    }

    private void warnOnce(String reason, long remaining) {
        synchronized (lock) {
            if (warned) {
                return;
            }
            warned = true;
        }
        log.warn("rate limit: {} — {} s left exceeds max wait {} s, skipping requests",
                reason, remaining / 1000 + 1, maxWaitMillis / 1000);
    }
}
