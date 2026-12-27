package com.artech.portfolio.share.repository;

import com.artech.portfolio.share.entity.ShareHoldingInvestor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ShareHoldingInvestorRepository extends JpaRepository<ShareHoldingInvestor, Long> {

    List<ShareHoldingInvestor> findByHolding_IdOrderBySortOrderAscIdAsc(Long holdingId);

    @Query("select count(m) from ShareHoldingInvestor m where m.investor.id = :investorId")
    long countByInvestorId(@Param("investorId") Long investorId);
}
