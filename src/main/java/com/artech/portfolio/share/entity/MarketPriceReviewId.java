package com.artech.portfolio.share.entity;

import lombok.Data;

import java.io.Serializable;

/** SHARE_V6 12: composite key of Review Market Price Feed (ISIN and client id). */
@Data
public class MarketPriceReviewId implements Serializable {
    private String isin;
    private Long clientId;
}
