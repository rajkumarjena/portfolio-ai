package com.artech.portfolio.smallcase.dto;

import lombok.Data;

import java.math.BigDecimal;

/** SC_V1 section 4 C1: the totals band below the grid. */
@Data
public class SmallcaseTotalsView {
    private BigDecimal moneyPutIn = BigDecimal.ZERO;
    private BigDecimal smcCharge = BigDecimal.ZERO;
    private BigDecimal brokerage = BigDecimal.ZERO;
    private BigDecimal actualCost = BigDecimal.ZERO;
    private BigDecimal totalReinvestment = BigDecimal.ZERO;
    private BigDecimal currentInvestment = BigDecimal.ZERO;
    private BigDecimal totalDividend = BigDecimal.ZERO;
}
