package com.artech.portfolio.credential.service.impl;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.credential.dto.CredentialRequest;
import com.artech.portfolio.credential.dto.CredentialView;
import com.artech.portfolio.credential.dto.VaultStatusView;
import com.artech.portfolio.credential.entity.Credential;
import com.artech.portfolio.credential.entity.CredentialAudit;
import com.artech.portfolio.credential.entity.VaultConfig;
import com.artech.portfolio.credential.repository.CredentialAuditRepository;
import com.artech.portfolio.credential.repository.CredentialRepository;
import com.artech.portfolio.credential.repository.VaultConfigRepository;
import com.artech.portfolio.credential.service.CredentialVaultService;
import com.artech.portfolio.credential.service.VaultSession;
import com.artech.portfolio.credential.util.VaultConstants;
import com.artech.portfolio.credential.util.VaultCrypto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * CRED_V2 - the vault itself, one per user.
 *
 * <p>Every method is scoped to the signed-in client's PAN: their own vault_config
 * row, their own DEK, their own credentials. Two users therefore have two
 * unrelated Master Passwords and two unrelated DEKs, and one user can never open
 * another's vault even with the application source code in hand.</p>
 *
 * <p>Two keys, never stored: the KEK (Argon2id of the Master Password and the
 * stored salt) only ever exists for the length of one call, and the DEK lives in
 * {@link VaultSession} while that browser session keeps the vault unlocked.
 * Passwords are encrypted with the DEK and a fresh IV each time, and every action
 * is written to credential_audit - without the password, the Master Password, a
 * key or any decrypted value.</p>
 */
@Service
public class CredentialVaultServiceImpl implements CredentialVaultService {

    private static final String WRONG_MASTER = "Master Password is incorrect";

    private final VaultConfigRepository configRepository;
    private final CredentialRepository credentialRepository;
    private final CredentialAuditRepository auditRepository;
    private final VaultSession session;
    private final CurrentUserService currentUserService;
    private final Clock clock;

    public CredentialVaultServiceImpl(VaultConfigRepository configRepository,
                                      CredentialRepository credentialRepository,
                                      CredentialAuditRepository auditRepository,
                                      VaultSession session,
                                      CurrentUserService currentUserService,
                                      Clock clock) {
        this.configRepository = configRepository;
        this.credentialRepository = credentialRepository;
        this.auditRepository = auditRepository;
        this.session = session;
        this.currentUserService = currentUserService;
        this.clock = clock;
    }

    @Override
    public VaultStatusView status() {
        String pan = ownerPan();
        return new VaultStatusView(configOf(pan) != null,
                session.isUnlocked(sessionKey(pan)),
                VaultConstants.SESSION_MINUTES);
    }

    @Override
    @Transactional
    public void setup(String masterPassword, String confirmPassword) {
        String pan = ownerPan();
        if (configOf(pan) != null) {
            throw new IllegalArgumentException(
                    "You already have a vault - unlock it with its Master Password");
        }
        validateNewMasterPassword(masterPassword, confirmPassword);

        byte[] salt = VaultCrypto.randomBytes(VaultConstants.SALT_BYTES);
        SecretKey kek = VaultCrypto.deriveKek(masterPassword, salt);
        byte[] dek = VaultCrypto.randomDekBytes();

        // Only the wrapped DEK and the salt reach the database.
        VaultCrypto.Sealed wrapped = VaultCrypto.encrypt(kek, dek);

        LocalDateTime now = LocalDateTime.now(clock);
        VaultConfig config = new VaultConfig();
        // The id column of the existing table has no auto-increment; the single
        // pooled writer connection keeps this read-and-insert pair serialized.
        config.setId(configRepository.maxId() + 1);
        config.setOwnerPan(pan);
        config.setSalt(VaultCrypto.base64(salt));
        config.setEncryptedDek(VaultCrypto.base64(wrapped.cipherText()));
        config.setDekIv(VaultCrypto.base64(wrapped.iv()));
        config.setCreatedAt(now);
        config.setUpdatedAt(now);
        configRepository.save(config);

        session.unlock(sessionKey(pan), dek);
    }

    @Override
    public void unlock(String masterPassword) {
        String pan = ownerPan();
        session.unlock(sessionKey(pan), dekOf(requireConfig(pan), masterPassword));
        audit(VaultConstants.ACTION_UNLOCK, null);
    }

    @Override
    public void lock() {
        session.lock(sessionKey(ownerPan()));
    }

    /**
     * CRED_V2: replace this user's Master Password. The current password has to
     * unwrap the DEK first, then the SAME DEK is wrapped again under a new salt and
     * a new KEK - so no credential has to be re-encrypted and nothing is lost.
     */
    @Override
    @Transactional
    public void changeMasterPassword(String currentPassword, String newPassword,
                                     String confirmPassword) {
        String pan = ownerPan();
        VaultConfig config = requireConfig(pan);

        // A wrong current password fails here, before anything is written.
        byte[] dek = dekOf(config, currentPassword);
        validateNewMasterPassword(newPassword, confirmPassword);
        if (newPassword.equals(currentPassword)) {
            throw new IllegalArgumentException(
                    "The new Master Password must be different from the current one");
        }

        byte[] salt = VaultCrypto.randomBytes(VaultConstants.SALT_BYTES);
        SecretKey kek = VaultCrypto.deriveKek(newPassword, salt);
        VaultCrypto.Sealed wrapped = VaultCrypto.encrypt(kek, dek);

        config.setSalt(VaultCrypto.base64(salt));
        config.setEncryptedDek(VaultCrypto.base64(wrapped.cipherText()));
        config.setDekIv(VaultCrypto.base64(wrapped.iv()));
        config.setUpdatedAt(LocalDateTime.now(clock));
        configRepository.save(config);

        // The DEK is unchanged, so this session stays unlocked.
        session.unlock(sessionKey(pan), dek);
        audit(VaultConstants.ACTION_CHANGE_MASTER_PASSWORD, null);
    }

    @Override
    public List<CredentialView> list() {
        // Ascending by Application Name. Sorted here as well as in the query so
        // the order is human-alphabetical ("gmail" before "Zerodha"): SQLite's
        // default BINARY collation puts every upper-case name first.
        List<Credential> rows = new ArrayList<>(
                credentialRepository.findByOwnerPanOrderByAppNameAsc(ownerPan()));
        rows.sort(Comparator.comparing(CredentialVaultServiceImpl::appNameOf,
                        String.CASE_INSENSITIVE_ORDER)
                .thenComparing(CredentialVaultServiceImpl::appNameOf));

        List<CredentialView> views = new ArrayList<>(rows.size());
        for (Credential credential : rows) {
            views.add(viewOf(credential));
        }
        return views;
    }

    private static String appNameOf(Credential credential) {
        String name = credential.getAppName();
        return name == null ? "" : name;
    }

    @Override
    @Transactional
    public CredentialView create(CredentialRequest request) {
        String pan = ownerPan();
        SecretKey dek = session.requireDek(sessionKey(pan));
        Credential credential = new Credential();
        credential.setOwnerPan(pan);
        apply(credential, request);
        if (request.password() == null || request.password().isEmpty()) {
            throw new IllegalArgumentException("Password is required");
        }
        encryptPassword(credential, request.password(), dek);

        LocalDateTime now = LocalDateTime.now(clock);
        credential.setCreatedAt(now);
        credential.setUpdatedAt(now);

        Credential saved = credentialRepository.save(credential);
        audit(VaultConstants.ACTION_CREATE, saved.getId());
        return viewOf(saved);
    }

    @Override
    @Transactional
    public CredentialView update(Long id, CredentialRequest request) {
        Credential credential = require(id);
        SecretKey dek = session.requireDek(sessionKey(ownerPan()));
        apply(credential, request);
        // An empty password keeps the stored ciphertext: the edit screen never
        // reveals a password, so it cannot resend it either.
        if (request.password() != null && !request.password().isEmpty()) {
            encryptPassword(credential, request.password(), dek);
        }
        credential.setUpdatedAt(LocalDateTime.now(clock));

        Credential saved = credentialRepository.save(credential);
        audit(VaultConstants.ACTION_UPDATE, id);
        return viewOf(saved);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Credential credential = require(id);
        credentialRepository.delete(credential);
        audit(VaultConstants.ACTION_DELETE, id);
    }

    @Override
    public String reveal(Long id, String masterPassword) {
        return decryptPassword(id, masterPassword, VaultConstants.ACTION_VIEW_PASSWORD);
    }

    @Override
    public String copy(Long id, String masterPassword) {
        return decryptPassword(id, masterPassword, VaultConstants.ACTION_COPY_PASSWORD);
    }

    // ------------------------------------------------------------------ internals

    /**
     * CRED_V1 Reveal/Copy: verify the Master Password again for THIS request,
     * unwrap this user's DEK with it, decrypt one password. The DEK obtained here
     * is not kept, so revealing never extends the session.
     */
    private String decryptPassword(Long id, String masterPassword, String action) {
        String pan = ownerPan();
        Credential credential = require(id);
        byte[] dek = dekOf(requireConfig(pan), masterPassword);
        try {
            byte[] plain = VaultCrypto.decrypt(VaultCrypto.key(dek),
                    VaultCrypto.unbase64(credential.getPasswordIv()),
                    VaultCrypto.unbase64(credential.getEncryptedPassword()));
            try {
                audit(action, id);
                return new String(plain, StandardCharsets.UTF_8);
            } finally {
                // The copy of the plaintext never outlives this method.
                Arrays.fill(plain, (byte) 0);
            }
        } catch (VaultCrypto.VaultCryptoException e) {
            // Tampered row or a DEK that does not belong to it - never guess.
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This credential cannot be decrypted with the current key");
        } finally {
            // This unwrapped key was needed for one call only.
            Arrays.fill(dek, (byte) 0);
        }
    }

    /**
     * KEK from the stored salt -> unwrap the DEK. A wrong password fails the GCM
     * tag. The KEK is wiped inside {@link VaultCrypto#deriveKek}; the returned DEK
     * bytes belong to the caller, which wipes them when it is done.
     */
    private byte[] dekOf(VaultConfig config, String masterPassword) {
        if (masterPassword == null || masterPassword.isEmpty()) {
            throw new IllegalArgumentException("Master Password is required");
        }
        SecretKey kek = VaultCrypto.deriveKek(masterPassword, VaultCrypto.unbase64(config.getSalt()));
        try {
            return VaultCrypto.decrypt(kek,
                    VaultCrypto.unbase64(config.getDekIv()),
                    VaultCrypto.unbase64(config.getEncryptedDek()));
        } catch (VaultCrypto.VaultCryptoException e) {
            throw new IllegalArgumentException(WRONG_MASTER);
        }
    }

    private void validateNewMasterPassword(String masterPassword, String confirmPassword) {
        if (masterPassword == null
                || masterPassword.length() < VaultConstants.MIN_MASTER_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("The Master Password must be at least "
                    + VaultConstants.MIN_MASTER_PASSWORD_LENGTH + " characters long");
        }
        if (masterPassword.length() > VaultConstants.MAX_MASTER_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("The Master Password is longer than "
                    + VaultConstants.MAX_MASTER_PASSWORD_LENGTH + " characters");
        }
        if (!masterPassword.equals(confirmPassword)) {
            throw new IllegalArgumentException("The two Master Passwords do not match");
        }
    }

    private void encryptPassword(Credential credential, String password, SecretKey dek) {
        VaultCrypto.Sealed sealed = VaultCrypto.encrypt(dek, password.getBytes(StandardCharsets.UTF_8));
        credential.setEncryptedPassword(VaultCrypto.base64(sealed.cipherText()));
        credential.setPasswordIv(VaultCrypto.base64(sealed.iv()));
    }

    /** The fields CRED_V1 lists for both screens, trimmed and bounded. */
    private void apply(Credential credential, CredentialRequest request) {
        // Client PAN is the signed-in client's own PAN, so it comes from the
        // session - the read-only screen field never decides it.
        credential.setClientPan(ownerPan());
        credential.setAppName(text(request.appName(), "Application Name", 120));
        credential.setUsername(text(request.username(), "Username", 160));
        credential.setWebsite(optionalText(request.website(), 300));
        credential.setNotes(optionalText(request.notes(), 2000));
    }

    private String text(String value, String label, int maxLength) {
        String text = value == null ? "" : value.strip();
        if (text.isEmpty()) {
            throw new IllegalArgumentException(label + " is required");
        }
        if (text.length() > maxLength) {
            throw new IllegalArgumentException(label + " is longer than " + maxLength + " characters");
        }
        return text;
    }

    private String optionalText(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.strip();
        return text.length() > maxLength ? text.substring(0, maxLength) : text;
    }

    /** One credential of the signed-in client, or 404 - never another client's row. */
    private Credential require(Long id) {
        List<Credential> rows = credentialRepository.findByIdAndOwnerPan(id, ownerPan());
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Credential not found");
        }
        return rows.get(0);
    }

    /** The canonical PAN of the signed-in client (the client row, not the input). */
    private String ownerPan() {
        return currentUserService.requireClient().getPan();
    }

    private String sessionKey(String pan) {
        return session.keyFor(pan);
    }

    /**
     * This user's vault row. An exact PAN match comes first; the case-insensitive
     * pass only rescues a row written before CRED_V2, so a user is never locked out
     * of a vault that is in fact theirs.
     */
    private VaultConfig configOf(String pan) {
        List<VaultConfig> rows = configRepository.findByOwnerPan(pan);
        if (!rows.isEmpty()) {
            return rows.get(0);
        }
        String wanted = pan.toUpperCase(Locale.ROOT);
        return configRepository.findAll().stream()
                .filter(row -> row.getOwnerPan() != null
                        && row.getOwnerPan().toUpperCase(Locale.ROOT).equals(wanted))
                .findFirst()
                .orElse(null);
    }

    private VaultConfig requireConfig(String pan) {
        VaultConfig config = configOf(pan);
        if (config == null) {
            throw new IllegalArgumentException(
                    "You have no vault yet - create one with a Master Password first");
        }
        return config;
    }

    private CredentialView viewOf(Credential credential) {
        return new CredentialView(credential.getId(), credential.getClientPan(),
                credential.getAppName(), credential.getUsername(), credential.getWebsite(),
                credential.getNotes(), credential.getCreatedAt(), credential.getUpdatedAt());
    }

    /** The audit row carries who and when - never what. */
    private void audit(String action, Long credentialId) {
        CredentialAudit entry = new CredentialAudit();
        entry.setActionType(action);
        entry.setCredentialId(credentialId);
        entry.setPerformedAt(LocalDateTime.now(clock));
        entry.setPerformedBy(currentUserService.currentPan());
        auditRepository.save(entry);
    }
}
