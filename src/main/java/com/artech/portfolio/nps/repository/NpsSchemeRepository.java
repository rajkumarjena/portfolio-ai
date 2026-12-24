package com.artech.portfolio.nps.repository;

import com.artech.portfolio.nps.entity.NpsScheme;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NpsSchemeRepository extends JpaRepository<NpsScheme, Long> {

    List<NpsScheme> findByAccount_IdOrderBySortOrderAscIdAsc(Long accountId);
}
