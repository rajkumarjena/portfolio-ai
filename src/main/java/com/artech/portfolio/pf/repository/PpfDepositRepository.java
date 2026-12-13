package com.artech.portfolio.pf.repository;

import com.artech.portfolio.pf.entity.PpfDeposit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PpfDepositRepository extends JpaRepository<PpfDeposit, Long> {

    List<PpfDeposit> findByAccount_IdOrderByDepositDateDesc(Long accountId);
}
