package com.artech.portfolio.pf.repository;

import com.artech.portfolio.pf.entity.PpfInterestCredit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PpfInterestCreditRepository extends JpaRepository<PpfInterestCredit, Long> {

    List<PpfInterestCredit> findByAccount_IdOrderByFinancialYearDesc(Long accountId);
}
