package com.artech.portfolio.report.util;

import com.artech.portfolio.report.dto.InvestmentReportInvestorView;
import com.artech.portfolio.report.dto.InvestmentReportRowView;
import com.artech.portfolio.report.dto.InvestmentReportView;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/** SHARE_V4 #5: shared arithmetic for the Shares and Smallcase investment reports. */
public final class InvestmentReportCalculator {

    private static final BigDecimal ZERO_2 = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private InvestmentReportCalculator() {
    }

    public static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO_2 : value.setScale(2, RoundingMode.HALF_UP);
    }

    public static InvestmentReportRowView row(LocalDate date, String name, String details,
                                              Long investorId, String investorName,
                                              BigDecimal investment, BigDecimal currentValue) {
        InvestmentReportRowView row = new InvestmentReportRowView();
        row.setDate(date);
        row.setName(name);
        row.setDetails(details);
        row.setInvestorId(investorId);
        row.setInvestorName(investorName);
        BigDecimal inv = nz(investment);
        BigDecimal current = nz(currentValue);
        row.setInvestment(inv);
        row.setCurrentValue(current);
        row.setReturns(current.subtract(inv).setScale(2, RoundingMode.HALF_UP));
        row.setReturnPct(percent(inv, current));
        return row;
    }

    public static void summarize(InvestmentReportView view) {
        BigDecimal totalInvestment = ZERO_2;
        BigDecimal totalCurrent = ZERO_2;
        Map<String, InvestmentReportInvestorView> byInvestor = new LinkedHashMap<>();
        for (InvestmentReportRowView row : view.getRows()) {
            BigDecimal inv = nz(row.getInvestment());
            BigDecimal current = nz(row.getCurrentValue());
            totalInvestment = totalInvestment.add(inv);
            totalCurrent = totalCurrent.add(current);
            String key = row.getInvestorId() == null
                    ? "u:" + row.getInvestorName() : "i:" + row.getInvestorId();
            InvestmentReportInvestorView summary = byInvestor.computeIfAbsent(key, k -> {
                InvestmentReportInvestorView created = new InvestmentReportInvestorView();
                created.setInvestorId(row.getInvestorId());
                created.setInvestorName(row.getInvestorName());
                return created;
            });
            summary.setInvestment(nz(summary.getInvestment().add(inv)));
            summary.setCurrentValue(nz(summary.getCurrentValue().add(current)));
        }
        for (InvestmentReportInvestorView summary : byInvestor.values()) {
            summary.setReturns(nz(summary.getCurrentValue().subtract(summary.getInvestment())));
            summary.setReturnPct(percent(summary.getInvestment(), summary.getCurrentValue()));
            view.getInvestorSummary().add(summary);
        }
        totalInvestment = nz(totalInvestment);
        totalCurrent = nz(totalCurrent);
        view.setTotalInvestment(totalInvestment);
        view.setCurrentValue(totalCurrent);
        view.setTotalReturn(nz(totalCurrent.subtract(totalInvestment)));
        view.setReturnPct(percent(totalInvestment, totalCurrent));
    }

    public static BigDecimal percent(BigDecimal investment, BigDecimal currentValue) {
        BigDecimal inv = nz(investment);
        if (inv.signum() == 0) {
            return ZERO_2;
        }
        return nz(currentValue).subtract(inv)
                .multiply(BigDecimal.valueOf(100))
                .divide(inv, 2, RoundingMode.HALF_UP);
    }
}
