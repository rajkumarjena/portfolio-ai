package com.artech.portfolio.smallcase.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** SC_V1: the one report payload for the single-page Smallcase screen. */
@Data
public class SmallcaseReportView {
    private Long id;
    private String name;
    private LocalDate asOf;
    private SmallcaseHeaderView header;
    private List<SmallcaseRowView> rows = new ArrayList<>();
    private SmallcaseTotalsView totals;
    private List<SmallcaseInvestorSummaryView> investorSummary = new ArrayList<>();
    private SmallcaseInvestorSummaryView grandTotal;
    private List<String> warnings = new ArrayList<>();
    private List<SmallcaseInvestorView> investors = new ArrayList<>();
}
