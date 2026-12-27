package com.artech.portfolio.report.dto;

import lombok.Data;

import java.math.BigDecimal;

/** One investor total in the investment vs return report. */
@Data
public class InvestmentReportInvestorView {
    private Long investorId;
    private String investorName;
    private BigDecimal investment = BigDecimal.ZERO;
    private BigDecimal currentValue = BigDecimal.ZERO;
    private BigDecimal returns = BigDecimal.ZERO;
    private BigDecimal returnPct = BigDecimal.ZERO;
}
