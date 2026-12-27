package com.artech.portfolio.report.dto;

import com.artech.portfolio.client.dto.ClientOptionView;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** SHARE_V4 #5: investment vs current value (return) report for Shares or Smallcase. */
@Data
public class InvestmentReportView {
    private LocalDate from;
    private LocalDate to;
    private Long investorId;
    private String investorName;
    private BigDecimal totalInvestment = BigDecimal.ZERO;
    private BigDecimal currentValue = BigDecimal.ZERO;
    private BigDecimal totalReturn = BigDecimal.ZERO;
    private BigDecimal returnPct = BigDecimal.ZERO;
    private List<ClientOptionView> investors = new ArrayList<>();
    private List<InvestmentReportInvestorView> investorSummary = new ArrayList<>();
    private List<InvestmentReportRowView> rows = new ArrayList<>();
}
