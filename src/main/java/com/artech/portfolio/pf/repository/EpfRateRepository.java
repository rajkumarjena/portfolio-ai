package com.artech.portfolio.pf.repository;

import com.artech.portfolio.pf.entity.EpfRate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface EpfRateRepository extends JpaRepository<EpfRate, Long> {

    List<EpfRate> findByAccount_IdOrderByEffectiveDateDesc(Long accountId);

    Optional<EpfRate> findByAccount_IdAndEffectiveDate(Long accountId, LocalDate effectiveDate);
}
