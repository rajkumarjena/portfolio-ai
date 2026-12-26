package com.artech.portfolio.share.dto;

import lombok.Data;

import java.math.BigDecimal;

/** SHARE_V1 A.7-10: the Total row under the Holding Entry Grid. */
@Data
public class ShareTotalsView {
    /** Sum of AVG Buy Price x Current Balance for every grid row. */
    private BigDecimal investment;
    /** Sum of Value (Current Balance x Closing Price) for every grid row. */
    private BigDecimal currentValue;
    /** ((Current Value - Investment) / Investment) x 100. */
    private BigDecimal returnPct;
}
