package com.artech.portfolio.pf.repository;

import com.artech.portfolio.pf.entity.EpfContribution;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EpfContributionRepository extends JpaRepository<EpfContribution, Long> {

    List<EpfContribution> findByAccount_IdOrderByContributionDateDesc(Long accountId);
}
