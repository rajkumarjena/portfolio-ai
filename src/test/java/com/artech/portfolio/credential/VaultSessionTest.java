package com.artech.portfolio.credential;

import com.artech.portfolio.credential.service.VaultSession;
import com.artech.portfolio.credential.util.VaultCrypto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CRED_V2 - the vault key must not outlive a login or its own five minute window,
 * and it must be wiped from memory when it goes.
 */
class VaultSessionTest {

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    /** A clock the test can move forward. */
    private static final class TestClock extends Clock {
        private Instant now;

        private TestClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void theKeyStopsWorkingFiveMinutesAfterValidation() {
        TestClock clock = new TestClock(Instant.parse("2026-12-14T10:00:00Z"));
        VaultSession session = new VaultSession(clock);
        byte[] dek = VaultCrypto.randomDekBytes();

        session.unlock("sid:one", dek);
        assertTrue(session.isUnlocked("sid:one"));

        // Four minutes later the key is still usable - it is a hard limit, not an idle timer.
        clock.advance(Duration.ofMinutes(4));
        SecretKey key = session.requireDek("sid:one");
        assertNotNull(key);

        // Activity does not extend the window: five minutes after validation it is gone.
        clock.advance(Duration.ofMinutes(1));
        assertFalse(session.isUnlocked("sid:one"), "the five minute window ended");
        assertArrayEquals(new byte[dek.length], dek, "the key bytes were wiped from memory");
    }

    @Test
    void lockingWipesTheKey() {
        VaultSession session = new VaultSession(Clock.systemUTC());
        byte[] dek = VaultCrypto.randomDekBytes();
        session.unlock("sid:one", dek);

        session.lock("sid:one");

        assertFalse(session.isUnlocked("sid:one"));
        assertArrayEquals(new byte[dek.length], dek, "locking does not leave the key in memory");
    }

    @Test
    void aNewLoginStartsWithALockedVault() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        VaultSession session = new VaultSession(Clock.systemUTC());
        String firstLogin = session.keyFor("AIGPR6090R");
        session.unlock(firstLogin, VaultCrypto.randomDekBytes());
        assertTrue(session.isUnlocked(session.keyFor("AIGPR6090R")));

        // Logout and login again in the same browser session.
        session.startNewLogin(request);

        assertFalse(session.isUnlocked(firstLogin), "the previous login's key is gone");
        assertFalse(session.isUnlocked(session.keyFor("AIGPR6090R")),
                "the new login must ask for the Master Password again");
    }

    @Test
    void logoutDropsTheKeyAndTheNextLoginStartsLocked() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        VaultSession session = new VaultSession(Clock.systemUTC());
        String key = session.keyFor("AIGPR6090R");
        session.unlock(key, VaultCrypto.randomDekBytes());
        assertTrue(session.isUnlocked(key));

        session.endSession(request);

        assertFalse(session.isUnlocked(key), "the logout removed the entry");
        assertFalse(session.isUnlocked(session.keyFor("AIGPR6090R")),
                "a fresh login token is not unlocked");
    }

    @Test
    void twoSessionsNeverShareAKey() {
        MockHttpServletRequest first = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(first));
        VaultSession session = new VaultSession(Clock.systemUTC());

        String firstKey = session.keyFor("AIGPR6090R");
        session.unlock(firstKey, VaultCrypto.randomDekBytes());

        MockHttpServletRequest second = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(second));
        String secondKey = session.keyFor("AIGPR6090R");

        assertFalse(firstKey.equals(secondKey), "each browser session has its own token");
        assertFalse(session.isUnlocked(secondKey), "the second session is still locked");
        assertTrue(session.isUnlocked(firstKey));
    }
}
