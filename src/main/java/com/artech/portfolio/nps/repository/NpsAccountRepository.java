package com.artech.portfolio.nps.repository;

import com.artech.portfolio.nps.entity.NpsAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface NpsAccountRepository extends JpaRepository<NpsAccount, Long> {

    /** One account per client (unique constraint); a list keeps SQLite happy. */
    List<NpsAccount> findByClientIdOrderByIdAsc(Long clientId);

    /** WIDGET_V1: NPS accounts owned by the given clients (Self or Family scope). */
    List<NpsAccount> findByClientIdInOrderByIdAsc(Collection<Long> clientIds);
}
