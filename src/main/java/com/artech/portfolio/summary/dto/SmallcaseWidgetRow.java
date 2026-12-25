package com.artech.portfolio.summary.dto;

import lombok.Data;

/**
 * SC_V4 #4: one scheme row of the Smallcase card on the dashboard - Current
 * Invest and Current Value for Self and Family, already computed on the server.
 */
@Data
public class SmallcaseWidgetRow {

    /** Scheme name shown in the left column. */
    private String label;

    /** Sum of Amount of all transactions that have an investor name. */
    private double selfInvestment;
    /** Current Value from the scheme header (Current Investment + Current Returns). */
    private double selfCurrentValue;

    /** Same two figures over the user plus every associated family member. */
    private double familyInvestment;
    private double familyCurrentValue;
}
