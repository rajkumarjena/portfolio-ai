package com.artech.portfolio.summary.controller;

import com.artech.portfolio.summary.dto.BondWidgetView;
import com.artech.portfolio.summary.dto.FixedIncomeWidgetView;
import com.artech.portfolio.summary.dto.MfWidgetView;
import com.artech.portfolio.summary.dto.MonthlyPlannerWidgetView;
import com.artech.portfolio.summary.dto.SmallcaseWidgetView;
import com.artech.portfolio.summary.service.FixedIncomeSummaryService;
import com.artech.portfolio.summary.service.MonthlyPlannerSummaryService;
import com.artech.portfolio.summary.service.PortfolioSummaryService;
import com.artech.portfolio.summary.service.SmallcaseSummaryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/**
 * BONDBP_V6 #1/#2: the portfolio-summary widget strip on top of the dashboard.
 * The strip currently holds the Bonds, Monthly Planner (MP_V4) and Mutual Funds
 * cards; each card has its own sibling endpoint instead of one ever-growing
 * payload.
 */
@RestController
@RequestMapping("/api/portfolio/summary")
public class PortfolioSummaryController {

    private final PortfolioSummaryService portfolioSummaryService;
    private final MonthlyPlannerSummaryService monthlyPlannerSummaryService;
    private final FixedIncomeSummaryService fixedIncomeSummaryService;
    private final SmallcaseSummaryService smallcaseSummaryService;

    public PortfolioSummaryController(PortfolioSummaryService portfolioSummaryService,
                                      MonthlyPlannerSummaryService monthlyPlannerSummaryService,
                                      FixedIncomeSummaryService fixedIncomeSummaryService,
                                      SmallcaseSummaryService smallcaseSummaryService) {
        this.portfolioSummaryService = portfolioSummaryService;
        this.monthlyPlannerSummaryService = monthlyPlannerSummaryService;
        this.fixedIncomeSummaryService = fixedIncomeSummaryService;
        this.smallcaseSummaryService = smallcaseSummaryService;
    }

    /** The Bonds widget: rows + Self/Family figures, fully computed server-side (#6). */
    @GetMapping("/bonds")
    public BondWidgetView bonds() {
        return portfolioSummaryService.getBondWidget();
    }

    /**
     * MFR_V11 #1/#4: the Mutual Funds widget - the card next to Bonds. Investment
     * and Market Value for Self and Family, computed entirely server-side with
     * the corrected rules of MFR_V12 #2-#7.
     */
    @GetMapping("/mutual-funds")
    public MfWidgetView mutualFunds() {
        return portfolioSummaryService.getMfWidget();
    }

    /**
     * WIDGET_V1: the Fixed Income widget - Term Deposit, PPF, EPF, APY and NPS
     * totals as of today, Invested and Market Value for Self and Family.
     */
    @GetMapping("/fixed-income")
    public FixedIncomeWidgetView fixedIncome() {
        return fixedIncomeSummaryService.getFixedIncomeWidget();
    }

    /**
     * SC_V4 #4: the Smallcase widget - per scheme Current Invest and Current
     * Value for Self and Family.
     */
    @GetMapping("/smallcase")
    public SmallcaseWidgetView smallcase() {
        return smallcaseSummaryService.getSmallcaseWidget();
    }

    /**
     * MP_V4: the Monthly Planner Summary - Self and Family, current and next
     * month, with one aggregated Miscellaneous row per section.
     */
    @GetMapping("/monthly-planner")
    public MonthlyPlannerWidgetView monthlyPlanner() {
        return monthlyPlannerSummaryService.getMonthlyPlannerWidget();
    }

    /** Clean 401/400 with {"message": ...} instead of a container error page. */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleStatus(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode())
                .body(Map.of("message", ex.getReason() == null ? ex.getMessage() : ex.getReason()));
    }
}
