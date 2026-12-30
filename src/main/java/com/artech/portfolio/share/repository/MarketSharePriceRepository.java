package com.artech.portfolio.share.repository;

import com.artech.portfolio.share.entity.MarketSharePrice;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MarketSharePriceRepository extends JpaRepository<MarketSharePrice, String> {
}
