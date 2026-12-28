package com.artech.portfolio.bondsip.repository;

import com.artech.portfolio.bondsip.entity.BondSip;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface BondSipRepository extends JpaRepository<BondSip, Long> {

    /** Per-user scoping (CONSISTENCY.md 6): the screen lists the signed-in client's own SIPs. */
    List<BondSip> findByClientIdOrderByIdAsc(Long clientId);

    /** BOND_V11 #5: the multi-select client filter of the Bond SIP screen. */
    List<BondSip> findByClientIdInOrderByIdAsc(Collection<Long> clientIds);

    /**
     * Active SIPs (CREATED = nothing generated yet, INPROGRESS = recurring).
     * The due-date check is done in the service against the injected clock, so
     * SQLite date storage or comparison differences can never hide a SIP.
     */
    List<BondSip> findByStatusInOrderBySipDateAsc(List<String> statuses);

    /** The same candidates narrowed to the clients being synced. */
    List<BondSip> findByClientIdInAndStatusInOrderBySipDateAsc(
            Collection<Long> clientIds, List<String> statuses);
}
