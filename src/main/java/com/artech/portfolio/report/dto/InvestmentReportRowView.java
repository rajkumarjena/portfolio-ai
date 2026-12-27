package com.artech.portfolio.report.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One report line: one stock or smallcase for one investor. */
@Data
public class InvestmentReportRowView {
    private LocalDate date;
    private String name;
    private String details;
    private Long investorId;
    private String investorName;
    private BigDecimal investment = BigDecimal.ZERO;
    private BigDecimal currentValue = BigDecimal.ZERO;
    private BigDecimal returns = BigDecimal.ZERO;
    private BigDecimal returnPct = BigDecimal.ZERO;
}
