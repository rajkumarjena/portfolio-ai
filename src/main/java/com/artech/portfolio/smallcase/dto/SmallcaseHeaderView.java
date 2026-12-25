package com.artech.portfolio.smallcase.dto;

import lombok.Data;

import java.math.BigDecimal;

/** SC_V2: the header metric tiles in report order. */
@Data
public class SmallcaseHeaderView {
    private BigDecimal realizedReturns = BigDecimal.ZERO;
    private BigDecimal currentReturns = BigDecimal.ZERO;
    private BigDecimal totalDividend = BigDecimal.ZERO;
    private BigDecimal totalReturns = BigDecimal.ZERO;
    private BigDecimal currentInvestment = BigDecimal.ZERO;
    private BigDecimal currentValue = BigDecimal.ZERO;
    private BigDecimal dividends = BigDecimal.ZERO;
}
