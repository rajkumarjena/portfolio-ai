package com.artech.portfolio.smallcase.dto;

import lombok.Data;

import java.math.BigDecimal;

/** SC_V1 section 4 C2: one investor summary row (also used for TOTAL). */
@Data
public class SmallcaseInvestorSummaryView {
    private Long investorId;
    private String investorName;
    private BigDecimal moneyPutIn = BigDecimal.ZERO;
    private BigDecimal smcCharge = BigDecimal.ZERO;
    private BigDecimal brokerage = BigDecimal.ZERO;
    private BigDecimal actualCost = BigDecimal.ZERO;
    private BigDecimal currentInvestment = BigDecimal.ZERO;
    /** Current Invt + Return: the allocated current market value. */
    private BigDecimal currentValue = BigDecimal.ZERO;
}
