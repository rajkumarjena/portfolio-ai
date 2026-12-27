package com.artech.portfolio.share.repository;

import com.artech.portfolio.share.entity.ShareHoldingInvestor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ShareHoldingInvestorRepository extends JpaRepository<ShareHoldingInvestor, Long> {

    List<ShareHoldingInvestor> findByHolding_IdOrderBySortOrderAscIdAsc(Long holdingId);
}
