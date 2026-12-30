package com.artech.portfolio.share.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * SHARE_V6: Market Share Price Feed - one central row per ISIN shared by all
 * clients. ISIN is the primary key.
 */
@Entity
@Table(name = "market_share_price")
@Data
public class MarketSharePrice {

    @Id
    @Column(length = 255)
    private String isin;

    @Column(length = 500)
    private String description;

    @Column(precision = 19, scale = 4)
    private BigDecimal marketPrice;

    /** Date when this market price was recorded. */
    private LocalDate priceDate;
}
