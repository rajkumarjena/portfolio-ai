package com.artech.portfolio.credential;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.credential.dto.CredentialRequest;
import com.artech.portfolio.credential.dto.CredentialView;
import com.artech.portfolio.credential.dto.VaultStatusView;
import com.artech.portfolio.credential.entity.Credential;
import com.artech.portfolio.credential.entity.CredentialAudit;
import com.artech.portfolio.credential.repository.CredentialAuditRepository;
import com.artech.portfolio.credential.repository.CredentialRepository;
import com.artech.portfolio.credential.repository.VaultConfigRepository;
import com.artech.portfolio.credential.service.CredentialVaultService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * CRED_V2 end to end on a throwaway SQLite database (never the real
 * portfolio.db): two users with two independent vaults, the whole credential flow,
 * the Master Password change, ownership isolation and the audit trail.
 */
@SpringBootTest
class CredentialVaultFlowTest {

    private static final String OWNER = "ABCDE1234F";
    private static final String OTHER = "ZZZZZ9999Z";
    private static final String MASTER = "MyPortfolio@2026";
    private static final String OTHER_MASTER = "AnotherUser@2026";
    private static final String NEW_MASTER = "MyPortfolio@2027";
    private static final String PASSWORD = "MySecretPassword123";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws Exception {
        Path file = Files.createTempFile("credential-vault-", ".db");
        Files.deleteIfExists(file);
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + file.toAbsolutePath());
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }

    @Autowired
    private CredentialVaultService vaultService;

    @Autowired
    private CredentialRepository credentialRepository;

    @Autowired
    private CredentialAuditRepository auditRepository;

    @Autowired
    private VaultConfigRepository configRepository;

    @MockitoBean
    private CurrentUserService currentUserService;

    private Client client(String pan, long id) {
        Client client = new Client();
        client.setId(id);
        client.setName("Test User");
        client.setPan(pan);
        return client;
    }

    private void signIn(String pan) {
        long id = OWNER.equals(pan) ? 1L : 2L;
        when(currentUserService.requireClient()).thenReturn(client(pan, id));
        when(currentUserService.currentPan()).thenReturn(pan);
    }

    @Test
    void eachUserHasAnIndependentVault() {
        signIn(OWNER);

        // ---------------------------------------------------------- create vault
        VaultStatusView before = vaultService.status();
        assertFalse(before.initialized(), "a fresh database has no vault for this user");
        assertFalse(before.unlocked(), "nothing is in memory yet");

        vaultService.setup(MASTER, MASTER);

        VaultStatusView afterSetup = vaultService.status();
        assertTrue(afterSetup.initialized(), "this user's vault_config row now exists");
        assertTrue(afterSetup.unlocked(), "setup leaves the vault unlocked");
        assertEquals(1, configRepository.findByClientId(1L).size(),
                "the vault row is owned by the signed-in user");

        // -------------------------------------------------------- add credential
        CredentialView created = vaultService.create(new CredentialRequest(
                "Gmail", "raj@gmail.com", PASSWORD, "gmail.com", "personal mail"));
        assertNotNull(created.id());
        assertEquals("Gmail", created.appName());

        // The database must only ever hold the ciphertext.
        Credential stored = credentialRepository.findById(created.id()).orElseThrow();
        assertNotEquals(PASSWORD, stored.getEncryptedPassword());
        assertFalse(stored.getEncryptedPassword().contains(PASSWORD));
        assertNotNull(stored.getPasswordIv());

        // ------------------------------------------------------- reveal and copy
        assertThrows(IllegalArgumentException.class,
                () -> vaultService.reveal(created.id(), "WrongPassword@1"),
                "a wrong Master Password is rejected");
        assertEquals(PASSWORD, vaultService.reveal(created.id(), MASTER));
        assertEquals(PASSWORD, vaultService.copy(created.id(), MASTER));

        // --------------------------------------------------------------- edit
        vaultService.update(created.id(), new CredentialRequest(
                "Gmail Work", "raj@gmail.com", "", "mail.google.com", "work"));
        Credential edited = credentialRepository.findById(created.id()).orElseThrow();
        assertEquals("Gmail Work", edited.getAppName());
        assertEquals(PASSWORD, vaultService.reveal(created.id(), MASTER),
                "a blank password keeps the stored ciphertext");

        // Empty password on a NEW credential is refused.
        assertThrows(IllegalArgumentException.class, () -> vaultService.create(
                new CredentialRequest("Zerodha", "raj123", "", null, null)));

        // The owner is always the signed-in client id; no PAN is stored.
        CredentialView zerodha = vaultService.create(
                new CredentialRequest("Zerodha", "raj123", PASSWORD, null, null));
        assertEquals(1L, credentialRepository.findById(zerodha.id()).orElseThrow().getClientId(),
                "the signed-in client id is stored");

        // Listing is ascending by App Name, ignoring case.
        CredentialView apple = vaultService.create(
                new CredentialRequest("apple", "apple-id", PASSWORD, null, null));
        assertEquals(List.of("apple", "Gmail Work", "Zerodha"),
                vaultService.list().stream().map(CredentialView::appName).toList(),
                "records are listed in ascending App Name order");

        // ------------------------------------------------------------- lock
        vaultService.lock();
        assertFalse(vaultService.status().unlocked());
        assertThrows(IllegalStateException.class, () -> vaultService.create(
                new CredentialRequest("Zerodha", "raj123", PASSWORD, null, null)),
                "a locked vault cannot encrypt a new credential");

        vaultService.unlock(MASTER);
        assertTrue(vaultService.status().unlocked());

        // ------------------------------------------- second, independent vault
        signIn(OTHER);
        assertFalse(vaultService.status().initialized(),
                "another user does not see the first user's vault");
        assertFalse(vaultService.status().unlocked(), "and does not inherit its key");
        assertTrue(vaultService.list().isEmpty(), "one client never sees another's rows");
        assertThrows(ResponseStatusException.class,
                () -> vaultService.reveal(created.id(), MASTER));

        vaultService.setup(OTHER_MASTER, OTHER_MASTER);
        assertEquals(2, configRepository.count(), "each user owns exactly one vault row");
        assertThrows(IllegalArgumentException.class,
                () -> vaultService.unlock(MASTER),
                "the first user's Master Password cannot open the second vault");
        vaultService.unlock(OTHER_MASTER);

        // A second setup for the same user must not replace the first vault.
        assertThrows(IllegalArgumentException.class,
                () -> vaultService.setup("Something@2026", "Something@2026"),
                "a user cannot create a second vault");

        // --------------------------------------------- master password change
        signIn(OWNER);
        assertThrows(IllegalArgumentException.class,
                () -> vaultService.changeMasterPassword("WrongPassword@1", NEW_MASTER, NEW_MASTER),
                "the current password is required");
        assertThrows(IllegalArgumentException.class,
                () -> vaultService.changeMasterPassword(MASTER, "short", "short"),
                "a short new password is refused");
        assertThrows(IllegalArgumentException.class,
                () -> vaultService.changeMasterPassword(MASTER, NEW_MASTER, "Other@2027"),
                "the confirmation must match");
        assertThrows(IllegalArgumentException.class,
                () -> vaultService.changeMasterPassword(MASTER, MASTER, MASTER),
                "the new password must differ from the current one");

        vaultService.changeMasterPassword(MASTER, NEW_MASTER, NEW_MASTER);
        assertThrows(IllegalArgumentException.class,
                () -> vaultService.unlock(MASTER), "the old Master Password is gone");
        vaultService.unlock(NEW_MASTER);
        assertEquals(PASSWORD, vaultService.reveal(created.id(), NEW_MASTER),
                "changing the password re-wraps the same key, so nothing is lost");

        // The second vault's password is untouched by the first user's change.
        signIn(OTHER);
        vaultService.unlock(OTHER_MASTER);
        assertTrue(vaultService.status().unlocked());

        // ------------------------------------------------------------- delete
        signIn(OWNER);
        vaultService.delete(created.id());
        vaultService.delete(zerodha.id());
        vaultService.delete(apple.id());
        assertTrue(vaultService.list().isEmpty());

        // -------------------------------------------------------------- audit
        List<CredentialAudit> audit = auditRepository.findAll();
        List<String> actions = audit.stream().map(CredentialAudit::getActionType).toList();
        assertTrue(actions.containsAll(List.of("CREATE", "UPDATE", "VIEW_PASSWORD",
                        "COPY_PASSWORD", "DELETE", "CHANGE_MASTER_PASSWORD")),
                "every action is audited: " + actions);
        assertTrue(audit.stream().allMatch(a -> Long.valueOf(1L).equals(a.getPerformedByClientId())
                        || Long.valueOf(2L).equals(a.getPerformedByClientId())),
                "the audit names the client id, never the password");
        CredentialAudit change = audit.stream()
                .filter(a -> "CHANGE_MASTER_PASSWORD".equals(a.getActionType()))
                .findFirst().orElseThrow();
        assertEquals(1L, change.getPerformedByClientId());
        assertEquals(null, change.getCredentialId(), "a password change has no credential");
    }
}
