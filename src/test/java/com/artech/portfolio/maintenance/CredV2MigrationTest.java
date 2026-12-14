package com.artech.portfolio.maintenance;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * CRED_V2 migration on a throwaway SQLite database: the one ownerless vault row of
 * the single-user vault must be handed to the client who owns the credentials, must
 * keep its salt and wrapped DEK, and must never be moved a second time.
 */
@SpringBootTest
class CredV2MigrationTest {

    private static final String LOGIN_PAN = "AIGPR6090R";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws Exception {
        Path file = Files.createTempFile("cred-v2-migration-", ".db");
        Files.deleteIfExists(file);
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + file.toAbsolutePath());
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private CredV2Migration migration;

    private long vaultId;

    @BeforeEach
    void legacyRows() {
        jdbc.update("DELETE FROM vault_config");
        jdbc.update("DELETE FROM credentials");
        jdbc.update("DELETE FROM client WHERE pan IN (?, ?, ?)", LOGIN_PAN, "AAAAA1111A", "BBBBB2222B");

        jdbc.update("""
                INSERT INTO client (name, pan, role, password_hash)
                VALUES ('Admin', 'AAAAA1111A', 'ADMIN', 'x')""");
        jdbc.update("""
                INSERT INTO client (name, pan, role, password_hash)
                VALUES ('Legacy User', ?, 'ADMIN', 'x')""", LOGIN_PAN);

        // The legacy single vault: one row, no owner, salt and wrapped DEK only.
        jdbc.update("""
                INSERT INTO vault_config (id, owner_pan, encrypted_dek, dek_iv, salt, created_at, updated_at)
                VALUES (1, NULL, 'wrapped-dek', 'iv-value', 'salt-value', NULL, NULL)""");
        vaultId = 1L;

        // Two credentials, both owned by the legacy user.
        for (String app : List.of("Gmail", "Zerodha")) {
            jdbc.update("""
                    INSERT INTO credentials (owner_pan, client_pan, app_name, username,
                        encrypted_password, password_iv, created_at, updated_at)
                    VALUES (?, ?, ?, 'user', 'cipher', 'iv', NULL, NULL)""",
                    LOGIN_PAN, LOGIN_PAN, app);
        }
    }

    @Test
    void theLegacyVaultGoesToTheOwnerOfTheCredentials() throws Exception {
        String owner = migration.migrate();

        assertEquals(LOGIN_PAN, owner, "the vault follows the credentials");
        assertEquals(LOGIN_PAN, jdbc.queryForObject(
                "SELECT owner_pan FROM vault_config WHERE id = ?", String.class, vaultId));

        // Nothing about the keys moved, so the current Master Password still works.
        assertEquals("wrapped-dek", jdbc.queryForObject(
                "SELECT encrypted_dek FROM vault_config WHERE id = ?", String.class, vaultId));
        assertEquals("salt-value", jdbc.queryForObject(
                "SELECT salt FROM vault_config WHERE id = ?", String.class, vaultId));

        // Idempotent: a second start finds nothing to do and reports nothing.
        assertNull(migration.migrate(), "an owned vault is never moved again");
        assertEquals(LOGIN_PAN, jdbc.queryForObject(
                "SELECT owner_pan FROM vault_config WHERE id = ?", String.class, vaultId));
    }
}
