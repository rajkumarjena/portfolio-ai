package com.artech.portfolio.share.repository;

import com.artech.portfolio.share.entity.ShareDematAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ShareDematAccountRepository extends JpaRepository<ShareDematAccount, Long> {

    List<ShareDematAccount> findByClientIdOrderByIdAsc(Long clientId);

    Optional<ShareDematAccount> findByIdAndClientId(Long id, Long clientId);

    @Query("select count(a) from ShareDematAccount a "
            + "where a.client.id = :clientId "
            + "and upper(a.dematAccountNumber) = upper(:dematAccountNumber)")
    long countByClientIdAndDematAccountNumberIgnoreCase(@Param("clientId") Long clientId,
                                                        @Param("dematAccountNumber") String dematAccountNumber);

    @Query("select count(a) from ShareDematAccount a "
            + "where a.client.id = :clientId "
            + "and upper(a.dematAccountNumber) = upper(:dematAccountNumber) "
            + "and a.id <> :excludeId")
    long countByClientIdAndDematAccountNumberIgnoreCaseExcludingId(
            @Param("clientId") Long clientId,
            @Param("dematAccountNumber") String dematAccountNumber,
            @Param("excludeId") Long excludeId);

    List<ShareDematAccount> findByClientIdAndPrimaryDematTrue(Long clientId);
}
