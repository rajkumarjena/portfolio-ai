package com.artech.portfolio.share.dto;

import lombok.Data;

import java.math.BigDecimal;

/** SHARE_V1 A: one row of the Holding Entry Grid. */
@Data
public class ShareHoldingRowView {
    private Long id;
    private String isin;
    private String description;
    private BigDecimal currentBalance;
    private BigDecimal pledgeBalance;
    private BigDecimal avgBuyPrice;
    private BigDecimal closingPrice;
    /** Read-only: Current Balance x Closing Price. */
    private BigDecimal value;
    /** True when a non-manual change waits for Accept or Reject. */
    private boolean pending;
    /** INSERT or UPDATE while pending; null when settled. */
    private String pendingType;
}
