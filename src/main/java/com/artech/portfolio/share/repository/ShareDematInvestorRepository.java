package com.artech.portfolio.share.repository;

import com.artech.portfolio.share.entity.ShareDematInvestor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShareDematInvestorRepository extends JpaRepository<ShareDematInvestor, Long> {

    List<ShareDematInvestor> findByDematAccount_IdOrderBySortOrderAscIdAsc(Long dematAccountId);

    Optional<ShareDematInvestor> findByIdAndDematAccount_Id(Long id, Long dematAccountId);
}
