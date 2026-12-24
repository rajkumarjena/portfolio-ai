package com.artech.portfolio.summary.dto;

import lombok.Data;

/**
 * WIDGET_V1: one row of the Fixed Income card - Term Deposit, PPF, EPF, APY
 * or NPS - with Invested and Current Market Value for Self and Family, already
 * computed on the server.
 */
@Data
public class FixedIncomeWidgetRow {

    /** Caption shown in the left column, e.g. "Term Deposit". */
    private String label;

    /** TERM_DEPOSIT | PPF | EPF | APY | NPS - machine hint. */
    private String key;

    /** Money put in by the signed-in user, as of today. */
    private double selfInvestment;
    /** Current value of that holding as of today, for the signed-in user. */
    private double selfMarketValue;

    /** Same two figures over the user plus every associated family member. */
    private double familyInvestment;
    private double familyMarketValue;
}
