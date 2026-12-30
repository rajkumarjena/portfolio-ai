package com.artech.portfolio.share.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/** SHARE_V6 6/7: one pending row of the Review Market Price Feed grid. */
@Data
public class MarketPriceReviewRowView {
    private String isin;
    private Long clientId;
    private String description;
    private BigDecimal marketPrice;
    private LocalDate lastUpdateDate;
    private LocalDate newDate;
}
