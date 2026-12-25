package com.artech.portfolio.summary.service;

import com.artech.portfolio.summary.dto.SmallcaseWidgetView;

/**
 * SC_V4 #4: the Smallcase widget of the dashboard - per scheme Current Invest
 * and Current Value for Self and Family.
 */
public interface SmallcaseSummaryService {

    SmallcaseWidgetView getSmallcaseWidget();
}
