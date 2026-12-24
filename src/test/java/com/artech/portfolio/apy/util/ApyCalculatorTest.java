package com.artech.portfolio.apy.util;

import com.artech.portfolio.apy.dto.ApyReport;
import com.artech.portfolio.apy.entity.ApyAccount;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * APY-NPS.md 1, 2: the APY contribution schedule follows the start date and the
 * periodicity, the value grows at the fed interest %, and the report splits it
 * by year and by any date range.
 */
class ApyCalculatorTest {

    @Test
    void contributionDatesRepeatByThePeriodicity() {
        LocalDate start = LocalDate.of(2026, 1, 15);
        LocalDate until = LocalDate.of(2027, 1, 20);

        assertEquals(List.of(LocalDate.of(2026, 1, 15), LocalDate.of(2026, 7, 15),
                        LocalDate.of(2027, 1, 15)),
                ApyCalculator.contributionDates(start, ApyConstants.HALF_YEARLY, until));

        assertEquals(13, ApyCalculator.contributionDates(start, ApyConstants.MONTHLY, until).size());
        assertEquals(2, ApyCalculator.contributionDates(start, ApyConstants.YEARLY, until).size());
    }

    @Test
    void valueGrowsAtTheFedRateFromEachContributionDate() {
        List<LocalDate> dates = ApyCalculator.contributionDates(
                LocalDate.of(2025, 1, 1), ApyConstants.YEARLY, LocalDate.of(2025, 6, 1));

        assertEquals(1, dates.size());
        assertEquals(1000, ApyCalculator.valueAt(dates, 1000, 0, LocalDate.of(2026, 1, 1)), 0.01);
        // One contribution on 01/01/2025 grows for one full year at 12%.
        assertEquals(1120, ApyCalculator.valueAt(dates, 1000, 12, LocalDate.of(2026, 1, 1)), 0.01);
    }

    @Test
    void reportTotalsFollowTheScheduleAndTheRate() {
        ApyAccount account = account(LocalDate.of(2026, 1, 15), ApyConstants.MONTHLY, 1000, 12);
        LocalDate today = LocalDate.of(2026, 3, 15);

        ApyReport report = ApyCalculator.report(account, null, null, null, today);

        assertTrue(report.isConfigured());
        assertEquals(3, report.getTotalContributions());
        assertEquals(3000, report.getTotalContribution(), 0.01);
        assertTrue(report.getCurrentValue() > 3000);
        assertEquals(report.getCurrentValue() - 3000, report.getGain(), 0.01);

        // The running year is the only row and it closes at the value of today.
        assertEquals(1, report.getYears().size());
        ApyReport.Row row = report.getYears().get(0);
        // January falls in the financial year that started on 1 April 2025.
        assertEquals("2025-2026", row.getFinancialYear());
        assertTrue(row.isInProgress());
        assertEquals(0, row.getOpeningValue(), 0.01);
        assertEquals(3000, row.getContributions(), 0.01);
        assertEquals(report.getCurrentValue(), row.getClosingValue(), 0.01);
        assertEquals(row.getGrowth(), report.getPeriodGrowth(), 0.01);
        assertEquals(3, report.getSchedule().size());
    }

    @Test
    void aYearKeepsItsClosingValueWhenTheNextYearIsSelected() {
        ApyAccount account = account(LocalDate.of(2025, 5, 1), ApyConstants.YEARLY, 10000, 10);
        LocalDate today = LocalDate.of(2026, 12, 24);

        ApyReport report = ApyCalculator.report(account, "2025-2026", null, null, today);

        assertEquals(List.of("2026-2027", "2025-2026"), report.getFinancialYears());
        assertEquals("2025-2026", report.getFinancialYear());
        assertEquals(1, report.getYears().size());
        ApyReport.Row first = report.getYears().get(0);
        assertEquals(10000, first.getContributions(), 0.01);
        // One contribution on 01/05/2025 grows to 31/03/2026 at 10%.
        assertTrue(first.getClosingValue() > 10900);
        assertTrue(first.getClosingValue() < 11100);
        assertEquals(first.getClosingValue(), first.getOpeningValue()
                + first.getContributions() + first.getGrowth(), 0.01);
    }

    @Test
    void dateRangeShowsContributionAndGrowthBetweenTwoDates() {
        ApyAccount account = account(LocalDate.of(2026, 1, 15), ApyConstants.MONTHLY, 1000, 12);
        LocalDate today = LocalDate.of(2026, 3, 15);

        ApyReport report = ApyCalculator.report(account, null,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28), today);

        assertEquals(1, report.getRangeContributions());
        assertEquals(1000, report.getRangeContribution(), 0.01);
        assertTrue(report.getRangeOpeningValue() > 1000);
        assertTrue(report.getRangeClosingValue() > report.getRangeOpeningValue());
        assertEquals(report.getRangeClosingValue() - report.getRangeOpeningValue() - 1000,
                report.getRangeGrowth(), 0.01);
    }

    @Test
    void aReversedRangeIsRejected() {
        ApyAccount account = account(LocalDate.of(2026, 1, 15), ApyConstants.MONTHLY, 1000, 12);

        assertThrows(RuntimeException.class, () -> ApyCalculator.report(account, null,
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 2, 1), LocalDate.of(2026, 3, 15)));

        assertTrue(ApyCalculator.contributionDates(LocalDate.of(2026, 1, 15),
                ApyConstants.MONTHLY, LocalDate.of(2026, 1, 14)).isEmpty());
    }

    private ApyAccount account(LocalDate start, String periodicity,
                               double amount, double rate) {
        ApyAccount account = new ApyAccount();
        account.setPran("500026482377");
        account.setContributionStartDate(start);
        account.setPeriodicity(periodicity);
        account.setContributionAmount(amount);
        account.setInterestRate(rate);
        account.setPensionAmount(5000);
        return account;
    }
}
