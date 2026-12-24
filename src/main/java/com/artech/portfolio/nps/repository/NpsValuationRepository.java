package com.artech.portfolio.nps.repository;

import com.artech.portfolio.nps.entity.NpsValuation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface NpsValuationRepository extends JpaRepository<NpsValuation, Long> {

    List<NpsValuation> findByAccount_IdOrderByValuationDateDescIdDesc(Long accountId);

    Optional<NpsValuation> findByAccount_IdAndValuationDate(Long accountId, LocalDate valuationDate);
}
