package com.artech.portfolio.share.repository;

import com.artech.portfolio.share.entity.ShareHolding;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShareHoldingRepository extends JpaRepository<ShareHolding, Long> {

    List<ShareHolding> findByClientIdOrderByIsinAscIdAsc(Long clientId);

    Optional<ShareHolding> findByIdAndClientId(Long id, Long clientId);

    Optional<ShareHolding> findByClientIdAndIsin(Long clientId, String isin);
}
