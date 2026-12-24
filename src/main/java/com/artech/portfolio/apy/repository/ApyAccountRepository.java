package com.artech.portfolio.apy.repository;

import com.artech.portfolio.apy.entity.ApyAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ApyAccountRepository extends JpaRepository<ApyAccount, Long> {

    /** One account per client (unique constraint); a list keeps SQLite happy. */
    List<ApyAccount> findByClientIdOrderByIdAsc(Long clientId);

    /** WIDGET_V1: APY accounts owned by the given clients (Self or Family scope). */
    List<ApyAccount> findByClientIdInOrderByIdAsc(Collection<Long> clientIds);
}
