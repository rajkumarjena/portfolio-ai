package com.artech.portfolio.share.dto;

import lombok.Data;

import java.math.BigDecimal;

/** SHARE_V6: one row of the Market Share Price Feed grid for the signed-in client. */
@Data
public class MarketPriceRowView {
    private String isin;
    private String description;
    /** Effective market price: the client's pending price, else the global price. */
    private BigDecimal marketPrice;
    /** True when the client's updated price is waiting for review. */
    private boolean pending;
}
