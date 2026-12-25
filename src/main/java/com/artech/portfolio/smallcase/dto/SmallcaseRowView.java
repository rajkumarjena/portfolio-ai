package com.artech.portfolio.smallcase.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/** SC_V1 section 3: one grid row in the exact 11-column report order. */
@Data
public class SmallcaseRowView {
    private Long id;
    private Long investorId;
    private String investorName;
    private String investmentType;
    private LocalDate investmentDate;
    private BigDecimal moneyPutIn;
    private BigDecimal smcCharge;
    private BigDecimal brokerage;
    /** Read-only: Money Put In + SMC Chg. + Brokerage. */
    private BigDecimal actualCost;
    private LocalDate reinvestDate;
    private BigDecimal reinvestAmount;
    private BigDecimal currentInvestment;
    private LocalDate dividendDate;
    private BigDecimal dividendAmount;
    private String notes;
}
