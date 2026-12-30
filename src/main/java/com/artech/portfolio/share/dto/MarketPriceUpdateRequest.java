package com.artech.portfolio.share.dto;

import lombok.Data;

import java.math.BigDecimal;

/** SHARE_V6 6: one market price update sent from the Market Share Price Feed grid. */
@Data
public class MarketPriceUpdateRequest {
    private String isin;
    private BigDecimal marketPrice;
}
