package com.artech.portfolio.smallcase.repository;

import com.artech.portfolio.smallcase.entity.SmallcaseRealizedGain;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SmallcaseRealizedGainRepository extends JpaRepository<SmallcaseRealizedGain, Long> {

    List<SmallcaseRealizedGain> findBySmallcase_IdOrderByAsOfDateDescIdDesc(Long smallcaseId);

    Optional<SmallcaseRealizedGain> findBySmallcase_IdAndAsOfDate(
            Long smallcaseId, LocalDate asOfDate);
}
