package com.artech.portfolio.smallcase.repository;

import com.artech.portfolio.smallcase.entity.SmallcaseTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SmallcaseTransactionRepository extends JpaRepository<SmallcaseTransaction, Long> {

    List<SmallcaseTransaction> findBySmallcase_IdAndDeletedFalseOrderByInvestmentDateAscIdAsc(
            Long smallcaseId);

    Optional<SmallcaseTransaction> findByIdAndSmallcase_IdAndDeletedFalse(Long id, Long smallcaseId);

    @Query("select count(t) from SmallcaseTransaction t where t.investor.id = :investorId")
    long countByInvestorId(@Param("investorId") Long investorId);
}
