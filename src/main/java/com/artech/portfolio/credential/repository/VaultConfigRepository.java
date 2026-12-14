package com.artech.portfolio.credential.repository;

import com.artech.portfolio.credential.entity.VaultConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/**
 * CRED_V2 - one vault configuration row per user.
 *
 * <p>Lookups stay List-returning because this project's SQLiteDialect cannot
 * translate Spring Data's "fetch first ? rows only" that an Optional-returning
 * finder would render (see ClientRepository).</p>
 */
public interface VaultConfigRepository extends JpaRepository<VaultConfig, Long> {

    /** The signed-in client's own vault row - never another user's. */
    List<VaultConfig> findByOwnerPan(String ownerPan);

    /**
     * The vault table has no auto-increment on id (CRED_V1 created it without
     * one), so a new vault takes the next number from here.
     */
    @Query("select coalesce(max(v.id), 0) from VaultConfig v")
    long maxId();
}
