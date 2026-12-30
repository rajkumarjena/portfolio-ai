package com.artech.portfolio.share.repository;

import com.artech.portfolio.share.entity.MarketPriceReview;
import com.artech.portfolio.share.entity.MarketPriceReviewId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MarketPriceReviewRepository
        extends JpaRepository<MarketPriceReview, MarketPriceReviewId> {

    List<MarketPriceReview> findByClientIdAndStatus(Long clientId, String status);

    Optional<MarketPriceReview> findByIsinAndClientId(String isin, Long clientId);

    List<MarketPriceReview> findByIsinAndStatus(String isin, String status);

    List<MarketPriceReview> findByStatusOrderByNewDateAscIsinAsc(String status);

    @Modifying
    @Query("delete from MarketPriceReview r where r.newDate < :cutoff")
    int deleteByNewDateBefore(@Param("cutoff") LocalDate cutoff);
}
