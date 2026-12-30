package com.artech.portfolio.credential.service;

import com.artech.portfolio.credential.util.VaultConstants;
import com.artech.portfolio.credential.util.VaultCrypto;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * CRED_V2 session management - the unwrapped DEKs live here and nowhere else.
 *
 * <p>An entry is keyed by a random login token that is stored in the HTTP session
 * and replaced on <strong>every successful login</strong>. That is what makes a
 * logout / login in the same browser safe: the old token is dropped at logout and
 * a new one is issued at login, so an earlier unlocked vault can never survive
 * into the next login, even though the browser keeps the same cookie session.</p>
 *
 * <p>An entry also has an absolute lifetime of
 * {@link VaultConstants#SESSION_MINUTES} minutes, counted from the last successful
 * Master Password verification (unlock, reveal, copy, change). Activity does not
 * extend it: after that window the DEK is wiped from memory and the Master
 * Password has to be entered again. The Master Password itself is never stored -
 * not in the HTTP session, not in memory after the call, not in the browser.</p>
 *
 * <p>Status polls never unlock anything and never extend the window.</p>
 */
@Service
public class VaultSession {

    /** HTTP session attribute that holds this login's random vault token. */
    public static final String TOKEN_ATTRIBUTE = "VAULT_SESSION_TOKEN";

    private static final String SESSION_PREFIX = "sid:";
    private static final String FALLBACK_PREFIX = "client:";
    private static final String OWNER_SEPARATOR = "|";
    private static final Duration LIFETIME =
            Duration.ofMinutes(VaultConstants.SESSION_MINUTES);

    private final Clock clock;

    /** Expired entries are wiped and removed on every call, so this cannot grow. */
    private final Map<String, Slot> slots = new HashMap<>();

    public VaultSession(Clock clock) {
        this.clock = clock;
    }

    /**
     * Key of the caller's session: this login's random token <em>and</em> the owner
     * client id.
     *
     * <p>Both parts matter. The token makes the entry belong to one login; the client
     * id makes sure that no stale token can ever open a different user's vault. Without
     * an HTTP request (background work and tests) the prefixed client id is the key.</p>
     */
    public synchronized String keyFor(String ownerKey) {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            return SESSION_PREFIX + tokenOf(attributes.getRequest().getSession(true))
                    + OWNER_SEPARATOR + (ownerKey == null ? "" : ownerKey);
        }
        return FALLBACK_PREFIX + ownerKey;
    }

    /**
     * Called on every successful login: the previous token's vault is locked and
     * its key wiped, then a brand new token is issued. A logout / login in the same
     * browser therefore always starts locked.
     */
    public synchronized void startNewLogin(HttpServletRequest request) {
        HttpSession httpSession = request.getSession(true);
        forget(httpSession);
        httpSession.setAttribute(TOKEN_ATTRIBUTE, newToken());
    }

    /** Called on logout: the DEK of this session is wiped and its token is removed. */
    public synchronized void endSession(HttpServletRequest request) {
        HttpSession httpSession = request.getSession(false);
        if (httpSession != null) {
            forget(httpSession);
        }
    }

    /** Unlock: this user's DEK has just been recovered from vault_config. */
    public synchronized void unlock(String sessionKey, byte[] dek) {
        prune();
        replace(sessionKey, new Slot(dek, Instant.now(clock).plus(LIFETIME)));
    }

    /** Lock now: wipe the key bytes and forget the entry. */
    public synchronized void lock(String sessionKey) {
        Slot slot = slots.remove(sessionKey);
        if (slot != null) {
            Arrays.fill(slot.dek(), (byte) 0);
        }
    }

    /** Read-only state for the screen - does not unlock or extend anything. */
    public synchronized boolean isUnlocked(String sessionKey) {
        prune();
        return liveSlot(sessionKey) != null;
    }

    /**
     * The DEK for one operation, or a clear error when the vault is locked or its
     * five minute window has passed.
     */
    public synchronized SecretKey requireDek(String sessionKey) {
        prune();
        Slot slot = liveSlot(sessionKey);
        if (slot == null) {
            throw new IllegalStateException(
                    "The vault is locked - enter the Master Password to unlock it again");
        }
        return new SecretKeySpec(slot.dek(), "AES");
    }

    /** The entry for this key when it is still inside its lifetime. */
    private Slot liveSlot(String sessionKey) {
        Slot slot = slots.get(sessionKey);
        if (slot == null) {
            return null;
        }
        if (!Instant.now(clock).isBefore(slot.expiresAt())) {
            lock(sessionKey);
            return null;
        }
        return slot;
    }

    /** Wipe every expired key, so a forgotten session cannot stay in memory. */
    private void prune() {
        Instant now = Instant.now(clock);
        slots.entrySet().removeIf(entry -> {
            if (now.isBefore(entry.getValue().expiresAt())) {
                return false;
            }
            Arrays.fill(entry.getValue().dek(), (byte) 0);
            return true;
        });
    }

    private void replace(String sessionKey, Slot slot) {
        Slot previous = slots.put(sessionKey, slot);
        if (previous != null && previous.dek() != slot.dek()) {
            Arrays.fill(previous.dek(), (byte) 0);
        }
    }

    /** Wipes every entry of this login token, whatever owner it belonged to. */
    private void forget(HttpSession httpSession) {
        Object token = httpSession.getAttribute(TOKEN_ATTRIBUTE);
        if (token instanceof String value && !value.isBlank()) {
            String prefix = SESSION_PREFIX + value + OWNER_SEPARATOR;
            var iterator = slots.entrySet().iterator();
            while (iterator.hasNext()) {
                var entry = iterator.next();
                if (entry.getKey().startsWith(prefix)) {
                    Arrays.fill(entry.getValue().dek(), (byte) 0);
                    iterator.remove();
                }
            }
        }
        httpSession.removeAttribute(TOKEN_ATTRIBUTE);
    }

    private String tokenOf(HttpSession httpSession) {
        Object existing = httpSession.getAttribute(TOKEN_ATTRIBUTE);
        if (existing instanceof String value && !value.isBlank()) {
            return value;
        }
        String token = newToken();
        httpSession.setAttribute(TOKEN_ATTRIBUTE, token);
        return token;
    }

    private String newToken() {
        return VaultCrypto.base64(VaultCrypto.randomBytes(32));
    }

    /** The DEK bytes plus the instant this entry stops being usable. */
    private record Slot(byte[] dek, Instant expiresAt) {
    }
}
