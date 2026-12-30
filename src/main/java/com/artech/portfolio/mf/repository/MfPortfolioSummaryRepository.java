package com.artech.portfolio.mf.repository;

import com.artech.portfolio.mf.entity.MfPortfolioSummary;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/** Accepted PORTFOLIO SUMMARY rows (MF.md 7a). */
public interface MfPortfolioSummaryRepository extends JpaRepository<MfPortfolioSummary, Long> {

    @Query("select s from MfPortfolioSummary s left join fetch s.amcReference where s.clientId = :clientId order by s.amcId")
    List<MfPortfolioSummary> findByClientIdOrderByAmc(@Param("clientId") Long clientId);

    @Query("select s from MfPortfolioSummary s left join fetch s.amcReference where s.clientId = :clientId and s.amcId = :amcId and s.total = false")
    List<MfPortfolioSummary> findHoldingsByClientAndAmc(@Param("clientId") Long clientId,
                                                        @Param("amcId") Long amcId);

    @Query("select s from MfPortfolioSummary s where s.clientId = :clientId and s.total = true")
    java.util.Optional<MfPortfolioSummary> findTotalByClient(@Param("clientId") Long clientId);

    /**
     * MFR_V12 #5: the printed "Total" line of every client in the scope - one
     * row per client - so the widget's last row is the statement's own total, not
     * a figure derived from the ledger.
     */
    @Query("select s from MfPortfolioSummary s where s.clientId in :clientIds and s.total = true")
    List<MfPortfolioSummary> findTotalsByClientIdIn(@Param("clientIds") Collection<Long> clientIds);

    @Modifying
    @Transactional
    @Query("delete from MfPortfolioSummary s where s.clientId = :clientId")
    int deleteByClientId(@Param("clientId") Long clientId);
}
