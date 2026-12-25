package com.artech.portfolio.summary.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * WIDGET_V1: payload of the Fixed Income widget card on the dashboard. Only
 * holdings that have a non-zero investment or market value are present.
 */
@Data
public class FixedIncomeWidgetView {

    /** "Today" the figures are valued on. */
    private LocalDate asOf;

    /** The visible rows in fixed order: Term Deposit, PPF, EPF, APY, NPS. */
    private List<FixedIncomeWidgetRow> rows = new ArrayList<>();

    /** Sums over all visible rows, one column each (Self/Family). */
    private double totalSelfInvestment;
    private double totalSelfMarketValue;
    private double totalFamilyInvestment;
    private double totalFamilyMarketValue;
}
