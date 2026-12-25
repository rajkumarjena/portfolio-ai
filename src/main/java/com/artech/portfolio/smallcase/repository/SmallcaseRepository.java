package com.artech.portfolio.smallcase.repository;

import com.artech.portfolio.smallcase.entity.Smallcase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SmallcaseRepository extends JpaRepository<Smallcase, Long> {

    List<Smallcase> findByClientIdOrderByNameAscIdAsc(Long clientId);

    List<Smallcase> findByClientIdIn(Collection<Long> clientIds);

    Optional<Smallcase> findByIdAndClientId(Long id, Long clientId);
}
