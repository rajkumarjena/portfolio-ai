package com.artech.portfolio.smallcase.repository;

import com.artech.portfolio.smallcase.entity.SmallcaseValuation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SmallcaseValuationRepository extends JpaRepository<SmallcaseValuation, Long> {

    List<SmallcaseValuation> findBySmallcase_IdOrderByAsOfDateDescIdDesc(Long smallcaseId);

    Optional<SmallcaseValuation> findBySmallcase_IdAndInvestor_IdAndAsOfDate(
            Long smallcaseId, Long investorId, LocalDate asOfDate);
}
