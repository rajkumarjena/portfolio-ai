package com.artech.portfolio.monthlyplanner.repository;

import com.artech.portfolio.monthlyplanner.entity.MonthlyFundTransfer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MonthlyFundTransferRepository extends JpaRepository<MonthlyFundTransfer, Long> {

    /** Every transfer the client sent, oldest first. */
    List<MonthlyFundTransfer> findByClientIdOrderByIdAsc(Long clientId);

    /** Every transfer the client received, oldest first. */
    List<MonthlyFundTransfer> findByPayeeClientIdOrderByIdAsc(Long payeeClientId);
}
