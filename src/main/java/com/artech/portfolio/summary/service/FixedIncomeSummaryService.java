package com.artech.portfolio.summary.service;

import com.artech.portfolio.summary.dto.FixedIncomeWidgetView;

/**
 * WIDGET_V1: the Fixed Income widget of the dashboard - Term Deposit, PPF,
 * EPF, APY and NPS totals as of today for Self and Family.
 */
public interface FixedIncomeSummaryService {

    FixedIncomeWidgetView getFixedIncomeWidget();
}
