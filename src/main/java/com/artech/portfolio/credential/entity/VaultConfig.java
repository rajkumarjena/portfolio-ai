package com.artech.portfolio.credential.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * CRED_V2 - one row per user: the DEK wrapped by the KEK and the Argon2 salt the
 * KEK is derived from.
 *
 * <p>{@link #ownerPan} makes the vault multi-user. Every row belongs to exactly one
 * client, so one user's Master Password can only unwrap that user's DEK - a stolen
 * database still needs the matching user's Master Password for each vault.</p>
 *
 * <p>There is deliberately no column for the Master Password, for the KEK or for
 * a plaintext DEK.</p>
 */
@Entity
@Table(name = "vault_config")
@Data
public class VaultConfig {

    /**
     * CRED_V1 created this table as "id bigint not null, primary key (id)" with no
     * auto-increment, so the vault assigns the next id itself (see
     * CredentialVaultServiceImpl) instead of asking the database for one.
     */
    @Id
    private Long id;

    /**
     * CRED_V2: the client this vault belongs to - the signed-in PAN, never a value
     * from the request body.
     *
     * <p>Nullable at the DATABASE level on purpose: Hibernate's ddl-auto=update
     * cannot add a NOT NULL column to a table that already holds rows (the
     * pre-CRED_V2 production row). The service always sets it and always looks a
     * vault up by it.</p>
     */
    @Column(name = "owner_pan", length = 20)
    private String ownerPan;

    /** DEK encrypted with the KEK (AES-256-GCM, base64). */
    @Column(name = "encrypted_dek", nullable = false, length = 1024)
    private String encryptedDek;

    /** IV used while encrypting the DEK. */
    @Column(name = "dek_iv", nullable = false, length = 64)
    private String dekIv;

    /** Argon2 salt (base64) - not a secret, but useless without the password. */
    @Column(nullable = false, length = 64)
    private String salt;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    /** Set when the Master Password (or the wrapped DEK) was last replaced. */
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
