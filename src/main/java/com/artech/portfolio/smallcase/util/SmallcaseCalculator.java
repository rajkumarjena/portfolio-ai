package com.artech.portfolio.smallcase.util;

import com.artech.portfolio.smallcase.dto.SmallcaseHeaderView;
import com.artech.portfolio.smallcase.dto.SmallcaseInvestorSummaryView;
import com.artech.portfolio.smallcase.dto.SmallcaseInvestorView;
import com.artech.portfolio.smallcase.dto.SmallcaseReportView;
import com.artech.portfolio.smallcase.dto.SmallcaseRowView;
import com.artech.portfolio.smallcase.dto.SmallcaseTotalsView;
import com.artech.portfolio.smallcase.entity.SmallcaseInvestor;
import com.artech.portfolio.smallcase.entity.SmallcaseTransaction;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SC_V2/SC_V3: pure arithmetic for the single-page report.
 *
 * <ul>
 *   <li>Actual Cost = Amount + SMC Chg. + Brokerage (per row and total).</li>
 *   <li>Total Dividend = sum of Amount on rows where Type is Dividend.</li>
 *   <li>Row Current Investment = 0 for Rebalance/Dividend rows. For named
 *       investment rows: Amount + (sum of Rebalance Amount / sum of named
 *       Amount) x Amount. Each value is rounded to 2 decimals.</li>
 *   <li>Total Current Investment = sum of row Current Investment.</li>
 *   <li>Total Returns = Realized Returns + Current Returns + Total Dividend.</li>
 *   <li>Current Value = Total Current Investment + Current Returns.</li>
 *   <li>Investor summary shows only investors with Amount greater than zero
 *       (SC_V3 #8g). Investor Current Invt + Return = (Current Value / Total
 *       Current Investment) x investor Current Invt.</li>
 * </ul>
 */
public final class SmallcaseCalculator {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private SmallcaseCalculator() {
    }

    public static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal add(BigDecimal a, BigDecimal b) {
        return nz(a).add(nz(b));
    }

    /** Actual Cost = Amount + SMC Chg. + Brokerage. */
    public static BigDecimal actualCost(BigDecimal amount, BigDecimal smcCharge, BigDecimal brokerage) {
        return nz(amount).add(nz(smcCharge)).add(nz(brokerage));
    }

    public static SmallcaseReportView build(Long id, String name,
                                            List<SmallcaseInvestor> investors,
                                            List<SmallcaseTransaction> transactions,
                                            BigDecimal realizedReturns,
                                            BigDecimal currentReturns,
                                            LocalDate asOf) {
        SmallcaseReportView view = new SmallcaseReportView();
        view.setId(id);
        view.setName(name);
        view.setAsOf(asOf);

        Map<Long, SmallcaseInvestorSummaryView> summaryByInvestor = new LinkedHashMap<>();
        for (SmallcaseInvestor investor : investors == null ? List.<SmallcaseInvestor>of() : investors) {
            SmallcaseInvestorView investorView = new SmallcaseInvestorView();
            investorView.setId(investor.getId());
            investorView.setName(investor.getName());
            view.getInvestors().add(investorView);

            SmallcaseInvestorSummaryView summary = new SmallcaseInvestorSummaryView();
            summary.setInvestorId(investor.getId());
            summary.setInvestorName(investor.getName());
            summaryByInvestor.put(investor.getId(), summary);
        }

        List<SmallcaseTransaction> rows = transactions == null
                ? List.<SmallcaseTransaction>of() : transactions;

        BigDecimal totalRebalance = ZERO;
        BigDecimal totalNamedAmount = ZERO;
        for (SmallcaseTransaction tx : rows) {
            if (type(tx) == SmallcaseInvestmentType.REBALANCE) {
                totalRebalance = add(totalRebalance, tx.getMoneyPutIn());
            } else if (isNamedInvestment(tx)) {
                totalNamedAmount = add(totalNamedAmount, tx.getMoneyPutIn());
            }
        }
        BigDecimal ratio = totalNamedAmount.signum() == 0
                ? ZERO
                : totalRebalance.divide(totalNamedAmount, 8, RoundingMode.HALF_UP);

        BigDecimal totalAmount = ZERO;
        BigDecimal totalSmc = ZERO;
        BigDecimal totalBrokerage = ZERO;
        BigDecimal totalCost = ZERO;
        BigDecimal totalCurrentInvestment = ZERO;
        BigDecimal totalDividend = ZERO;

        for (SmallcaseTransaction tx : rows) {
            SmallcaseRowView row = row(tx);
            BigDecimal currentInvestment = rowCurrentInvestment(tx, ratio);
            row.setCurrentInvestment(currentInvestment);
            view.getRows().add(row);

            totalAmount = add(totalAmount, tx.getMoneyPutIn());
            totalSmc = add(totalSmc, tx.getSmcCharge());
            totalBrokerage = add(totalBrokerage, tx.getBrokerage());
            totalCost = add(totalCost, row.getActualCost());
            totalCurrentInvestment = add(totalCurrentInvestment, currentInvestment);
            if (type(tx) == SmallcaseInvestmentType.DIVIDEND) {
                totalDividend = add(totalDividend, tx.getMoneyPutIn());
            }

            Long investorId = tx.getInvestor() == null ? null : tx.getInvestor().getId();
            SmallcaseInvestorSummaryView summary =
                    investorId == null ? null : summaryByInvestor.get(investorId);
            if (summary != null) {
                summary.setMoneyPutIn(add(summary.getMoneyPutIn(), tx.getMoneyPutIn()));
                summary.setSmcCharge(add(summary.getSmcCharge(), tx.getSmcCharge()));
                summary.setBrokerage(add(summary.getBrokerage(), tx.getBrokerage()));
                summary.setActualCost(add(summary.getActualCost(), row.getActualCost()));
                summary.setCurrentInvestment(
                        add(summary.getCurrentInvestment(), currentInvestment));
            }
        }

        SmallcaseTotalsView totals = new SmallcaseTotalsView();
        totals.setMoneyPutIn(totalAmount);
        totals.setSmcCharge(totalSmc);
        totals.setBrokerage(totalBrokerage);
        totals.setActualCost(totalCost);
        totals.setTotalReinvestment(ZERO);
        totals.setCurrentInvestment(totalCurrentInvestment);
        totals.setTotalDividend(totalDividend);
        view.setTotals(totals);

        BigDecimal realized = nz(realizedReturns);
        BigDecimal current = nz(currentReturns);
        BigDecimal totalReturns = realized.add(current).add(totalDividend)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal currentValue = totalCurrentInvestment.add(current)
                .setScale(2, RoundingMode.HALF_UP);

        SmallcaseHeaderView header = new SmallcaseHeaderView();
        header.setRealizedReturns(realized);
        header.setCurrentReturns(current);
        header.setTotalDividend(totalDividend);
        header.setDividends(totalDividend);
        header.setTotalReturns(totalReturns);
        header.setCurrentInvestment(totalCurrentInvestment);
        header.setCurrentValue(currentValue);
        view.setHeader(header);

        BigDecimal valueRatio = totalCurrentInvestment.signum() == 0
                ? ZERO
                : currentValue.divide(totalCurrentInvestment, 8, RoundingMode.HALF_UP);

        SmallcaseInvestorSummaryView grandTotal = new SmallcaseInvestorSummaryView();
        grandTotal.setInvestorName("TOTAL");
        for (SmallcaseInvestorSummaryView summary : summaryByInvestor.values()) {
            // SC_V3 #8g: only investors who invested (Amount greater than zero)
            // appear in the summary.
            if (summary.getMoneyPutIn() == null || summary.getMoneyPutIn().signum() <= 0) {
                continue;
            }
            BigDecimal allocated = nz(valueRatio.multiply(nz(summary.getCurrentInvestment())));
            summary.setCurrentValue(allocated);

            grandTotal.setMoneyPutIn(add(grandTotal.getMoneyPutIn(), summary.getMoneyPutIn()));
            grandTotal.setSmcCharge(add(grandTotal.getSmcCharge(), summary.getSmcCharge()));
            grandTotal.setBrokerage(add(grandTotal.getBrokerage(), summary.getBrokerage()));
            grandTotal.setActualCost(add(grandTotal.getActualCost(), summary.getActualCost()));
            grandTotal.setCurrentInvestment(
                    add(grandTotal.getCurrentInvestment(), summary.getCurrentInvestment()));
            view.getInvestorSummary().add(summary);
        }
        grandTotal.setCurrentValue(currentValue);
        view.setGrandTotal(grandTotal);
        return view;
    }

    private static BigDecimal rowCurrentInvestment(SmallcaseTransaction tx, BigDecimal ratio) {
        SmallcaseInvestmentType type = type(tx);
        if (type == SmallcaseInvestmentType.REBALANCE
                || type == SmallcaseInvestmentType.DIVIDEND) {
            return ZERO;
        }
        if (!isNamedInvestment(tx)) {
            return ZERO;
        }
        BigDecimal amount = nz(tx.getMoneyPutIn());
        return amount.add(ratio.multiply(amount)).setScale(2, RoundingMode.HALF_UP);
    }

    private static SmallcaseInvestmentType type(SmallcaseTransaction tx) {
        return SmallcaseInvestmentType.from(tx.getInvestmentType());
    }

    private static boolean isNamedInvestment(SmallcaseTransaction tx) {
        if (tx.getInvestor() == null || tx.getInvestor().getName() == null
                || tx.getInvestor().getName().isBlank()) {
            return false;
        }
        SmallcaseInvestmentType type = type(tx);
        return type != SmallcaseInvestmentType.REBALANCE
                && type != SmallcaseInvestmentType.DIVIDEND;
    }

    public static SmallcaseRowView row(SmallcaseTransaction tx) {
        SmallcaseRowView row = new SmallcaseRowView();
        row.setId(tx.getId());
        SmallcaseInvestor investor = tx.getInvestor();
        row.setInvestorId(investor == null ? null : investor.getId());
        row.setInvestorName(investor == null ? null : investor.getName());
        row.setInvestmentType(tx.getInvestmentType());
        row.setInvestmentDate(tx.getInvestmentDate());
        row.setMoneyPutIn(tx.getMoneyPutIn());
        row.setSmcCharge(tx.getSmcCharge());
        row.setBrokerage(tx.getBrokerage());
        row.setActualCost(actualCost(tx.getMoneyPutIn(), tx.getSmcCharge(), tx.getBrokerage()));
        row.setReinvestDate(tx.getReinvestDate());
        row.setReinvestAmount(tx.getReinvestAmount());
        row.setCurrentInvestment(tx.getCurrentInvestment());
        row.setDividendDate(tx.getDividendDate());
        row.setDividendAmount(tx.getDividendAmount());
        row.setNotes(tx.getNotes());
        return row;
    }
}
