package com.artech.portfolio.pf.repository;

import com.artech.portfolio.pf.entity.PpfAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface PpfAccountRepository extends JpaRepository<PpfAccount, Long> {

    /**
     * One account per client (unique constraint). A plain list keeps the query
     * free of Spring Data's "fetch first" limiting syntax, which the project's
     * SQLite dialect cannot translate.
     */
    List<PpfAccount> findByClientIdOrderByIdAsc(Long clientId);

    /** WIDGET_V1: PPF accounts owned by the given clients (Self or Family scope). */
    List<PpfAccount> findByClientIdInOrderByIdAsc(Collection<Long> clientIds);
}
