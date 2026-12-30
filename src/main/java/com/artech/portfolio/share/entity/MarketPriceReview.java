package com.artech.portfolio.share.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * SHARE_V6 6/12: Review Market Price Feed - temporary request table for user
 * market price updates. Composite key is ISIN plus the client id of the user
 * who sent the price. Rows older than 30 days are deleted automatically.
 */
@Entity
@Table(name = "market_price_review")
@IdClass(MarketPriceReviewId.class)
@Data
public class MarketPriceReview {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_ACCEPTED = "ACCEPTED";
    public static final String STATUS_REJECTED = "REJECTED";

    @Id
    @Column(length = 255)
    private String isin;

    @Id
    @Column(name = "client_id")
    private Long clientId;

    /** Proposed new market price. */
    @Column(precision = 19, scale = 4)
    private BigDecimal marketPrice;

    /** Date when the market price was last recorded before this request. */
    private LocalDate lastUpdateDate;

    /** Date when the user updated the share price and sent it for review. */
    private LocalDate newDate;

    @Column(length = 20)
    private String status;
}
