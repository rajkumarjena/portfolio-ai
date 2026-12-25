package com.artech.portfolio.smallcase.repository;

import com.artech.portfolio.smallcase.entity.SmallcaseInvestor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SmallcaseInvestorRepository extends JpaRepository<SmallcaseInvestor, Long> {

    List<SmallcaseInvestor> findBySmallcase_IdOrderBySortOrderAscIdAsc(Long smallcaseId);

    Optional<SmallcaseInvestor> findByIdAndSmallcase_Id(Long id, Long smallcaseId);

    boolean existsBySmallcase_IdAndNameIgnoreCase(Long smallcaseId, String name);
}
