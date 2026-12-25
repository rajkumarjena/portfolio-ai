package com.artech.portfolio.summary.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** SC_V4 #4: payload of the Smallcase card on the dashboard. */
@Data
public class SmallcaseWidgetView {

    /** Today the figures are valued on. */
    private LocalDate asOf;

    /** One row per scheme, ordered by scheme name. */
    private List<SmallcaseWidgetRow> rows = new ArrayList<>();

    /** Sums over all rows, one column each (Self/Family). */
    private double totalSelfInvestment;
    private double totalSelfCurrentValue;
    private double totalFamilyInvestment;
    private double totalFamilyCurrentValue;
}
