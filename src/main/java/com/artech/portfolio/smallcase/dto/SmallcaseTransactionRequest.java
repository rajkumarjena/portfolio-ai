package com.artech.portfolio.smallcase.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class SmallcaseTransactionRequest {
    private Long investorId;
    private String investmentType;
    private LocalDate investmentDate;
    private BigDecimal moneyPutIn;
    private BigDecimal smcCharge;
    private BigDecimal brokerage;
    private LocalDate reinvestDate;
    private BigDecimal reinvestAmount;
    private BigDecimal currentInvestment;
    private LocalDate dividendDate;
    private BigDecimal dividendAmount;
    private String notes;
}
