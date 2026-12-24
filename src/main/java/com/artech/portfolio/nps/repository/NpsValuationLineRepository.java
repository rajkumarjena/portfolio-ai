package com.artech.portfolio.nps.repository;

import com.artech.portfolio.nps.entity.NpsValuationLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NpsValuationLineRepository extends JpaRepository<NpsValuationLine, Long> {

    List<NpsValuationLine> findByValuation_Id(Long valuationId);

    List<NpsValuationLine> findByValuation_Account_Id(Long accountId);

    boolean existsByScheme_Id(Long schemeId);
}
