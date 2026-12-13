package com.artech.portfolio.pf.repository;

import com.artech.portfolio.pf.entity.PpfRate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PpfRateRepository extends JpaRepository<PpfRate, Long> {

    List<PpfRate> findByAccount_IdOrderByEffectiveDateDesc(Long accountId);

    Optional<PpfRate> findByAccount_IdAndEffectiveDate(Long accountId, LocalDate effectiveDate);
}
