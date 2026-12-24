package com.artech.portfolio.nps.util;

import com.artech.portfolio.nps.dto.NpsReport;
import com.artech.portfolio.nps.entity.NpsAccount;
import com.artech.portfolio.nps.entity.NpsScheme;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * APY-NPS.md 6-10: the NPS report follows the sample statement (nps.pdf) and
 * adds later monthly contributions at the last recorded NAV until a new
 * valuation date is recorded.
 */
class NpsCalculatorTest {

    private static final LocalDate STATEMENT_DATE = LocalDate.of(2026, 12, 24);

    @Test
    void reportMatchesTheSampleStatementFigures() {
        NpsAccount account = account();
        List<NpsScheme> schemes = schemes();
        NpsCalculator.Snapshot snapshot = statementSnapshot();

        NpsReport report = NpsCalculator.report(account, schemes, List.of(snapshot),
                STATEMENT_DATE, null, STATEMENT_DATE);

        assertTrue(report.isConfigured());
        assertFalse(report.isNoValuationYet());
        assertEquals(STATEMENT_DATE, report.getValuationDate());
        assertEquals(0, report.getLaterContributions());

        assertEquals(249364.00, report.getTotalContribution(), 0.01);
        assertEquals(303298.18, report.getCurrentValue(), 0.01);
        assertEquals(53934.18, report.getGain(), 0.01);

        NpsReport.SchemeRow e = report.getSchemes().get(0);
        assertEquals(226936.50, e.getValue(), 0.01);
        assertEquals(4091.0837, e.getUnits(), 0.0001);
        assertEquals(187023.00, e.getAllocatedContribution(), 0.01);
        assertEquals(1, report.getHistory().size());
        assertEquals(303298.18, report.getHistory().get(0).getValue(), 0.01);
    }

    @Test
    void laterMonthlyContributionsBuyUnitsAtTheLastNav() {
        NpsAccount account = account();
        List<NpsScheme> schemes = schemes();
        LocalDate reportDate = LocalDate.of(2027, 1, 24);

        NpsReport report = NpsCalculator.report(account, schemes, List.of(statementSnapshot()),
                reportDate, null, reportDate);

        // One monthly contribution of 3678.40 after the recorded date.
        assertEquals(1, report.getLaterContributions());
        assertEquals(253042.40, report.getTotalContribution(), 0.01);
        // The new money is worth its full amount at the same NAV.
        assertEquals(306976.58, report.getCurrentValue(), 0.01);

        NpsReport.SchemeRow e = report.getSchemes().get(0);
        double expectedUnits = 3678.40 * 0.75 / 55.4710;
        assertEquals(expectedUnits, e.getLaterUnits(), 0.0001);
        assertEquals(4091.0837 + expectedUnits, e.getUnits(), 0.0001);
    }

    @Test
    void reportDateBeforeFirstValuationShowsNoValuationYet() {
        NpsReport report = NpsCalculator.report(account(), schemes(), List.of(statementSnapshot()),
                LocalDate.of(2026, 11, 30), null, STATEMENT_DATE);

        assertTrue(report.isNoValuationYet());
        assertEquals(0, report.getCurrentValue(), 0.01);
        assertEquals(3, report.getSchemes().size());
        // The recorded date is still listed for the time-to-time comparison.
        assertEquals(1, report.getHistory().size());
    }

    @Test
    void aNewRecordedDateReplacesTheEstimate() {
        NpsCalculator.Snapshot newer = new NpsCalculator.Snapshot();
        newer.setDate(LocalDate.of(2027, 1, 24));
        newer.setTotalContribution(253042.40);
        newer.setLines(List.of(
                line(1L, 4140.0, 56.10),
                line(2L, 1525.0, 31.20),
                line(3L, 1040.0, 29.10)));

        NpsReport report = NpsCalculator.report(account(), schemes(),
                List.of(statementSnapshot(), newer), LocalDate.of(2027, 1, 24), null,
                LocalDate.of(2027, 1, 24));

        assertEquals(LocalDate.of(2027, 1, 24), report.getValuationDate());
        assertEquals(0, report.getLaterContributions());
        assertEquals(2, report.getHistory().size());
        assertEquals(LocalDate.of(2027, 1, 24), report.getHistory().get(0).getValuationDate());
        assertEquals(232254.00, report.getSchemes().get(0).getValue(), 0.01);
    }

    @Test
    void xirrProjectsTheCurrentValueAndFutureContributions() {
        LocalDate today = LocalDate.of(2026, 12, 24);
        LocalDate target = LocalDate.of(2027, 12, 24);

        NpsReport report = NpsCalculator.report(account(), schemes(), List.of(statementSnapshot()),
                today, target, today);

        assertEquals(target, report.getTargetDate());
        assertEquals(12, report.getProjectionMonths());
        assertEquals(12 * 3678.40, report.getFutureContribution(), 0.01);
        assertEquals(249364.00 + 12 * 3678.40, report.getTotalContributionAtProjection(), 0.01);
        // 8.02% a year on 303298.18 plus the monthly amount.
        assertTrue(report.getProjectedValue() > 303298.18 + 12 * 3678.40);
        assertTrue(report.getProjectedValue() < 400000);
    }

    @Test
    void projectionUsesTheEnteredMonthlyAmount() {
        LocalDate today = LocalDate.of(2026, 12, 24);
        LocalDate target = LocalDate.of(2027, 12, 24);

        NpsReport base = NpsCalculator.report(account(), schemes(), List.of(statementSnapshot()),
                today, target, today);
        NpsReport higher = NpsCalculator.report(account(), schemes(), List.of(statementSnapshot()),
                today, target, today, 10000.0);

        assertEquals(3678.40, base.getProjectionMonthlyContribution(), 0.01);
        assertEquals(10000.0, higher.getProjectionMonthlyContribution(), 0.01);
        assertEquals(12 * 10000.0, higher.getFutureContribution(), 0.01);
        assertEquals(249364.00 + 120000.0, higher.getTotalContributionAtProjection(), 0.01);
        assertTrue(higher.getProjectedValue() > base.getProjectedValue() + 12 * (10000.0 - 3678.40));
        // The value before the projection does not change with the entered amount.
        assertEquals(base.getCurrentValue(), higher.getCurrentValue(), 0.01);
    }

    @Test
    void contributionCountCountsTheStartMonthOnce() {
        assertEquals(0, NpsCalculator.contributionCount(
                LocalDate.of(2021, 11, 1), LocalDate.of(2021, 10, 31)));
        assertEquals(1, NpsCalculator.contributionCount(
                LocalDate.of(2021, 11, 1), LocalDate.of(2021, 11, 1)));
        assertEquals(62, NpsCalculator.contributionCount(
                LocalDate.of(2021, 11, 1), LocalDate.of(2026, 12, 24)));
    }

    @Test
    void aProjectionDateInThePastIsRejected() {
        LocalDate today = LocalDate.of(2026, 12, 24);
        assertThrows(RuntimeException.class, () -> NpsCalculator.report(account(), schemes(),
                List.of(statementSnapshot()), today, LocalDate.of(2026, 6, 1), today));
    }

    private NpsAccount account() {
        NpsAccount account = new NpsAccount();
        account.setPran("400080454393");
        account.setPopName("HDFC PENSION MANAGEMENT COMPANY LIMITED");
        account.setTierStatus("Active");
        account.setInvestmentOption("Active Choice");
        account.setNomineeName("SONALIKA MOHAPTRA");
        account.setNomineePercentage(100);
        account.setMonthlyContribution(3678.40);
        account.setContributionStartDate(LocalDate.of(2021, 11, 1));
        account.setXirrPercent(8.02);
        return account;
    }

    private List<NpsScheme> schemes() {
        NpsScheme e = scheme(1L, NpsConstants.SCHEME_E, 75);
        NpsScheme c = scheme(2L, NpsConstants.SCHEME_C, 15);
        NpsScheme g = scheme(3L, NpsConstants.SCHEME_G, 10);
        return List.of(e, c, g);
    }

    private NpsScheme scheme(Long id, String name, double percent) {
        NpsScheme scheme = new NpsScheme();
        scheme.setId(id);
        scheme.setSchemeName(name);
        scheme.setContributionPercent(percent);
        return scheme;
    }

    private NpsCalculator.Snapshot statementSnapshot() {
        NpsCalculator.Snapshot snapshot = new NpsCalculator.Snapshot();
        snapshot.setDate(STATEMENT_DATE);
        snapshot.setTotalContribution(249364.00);
        snapshot.setLines(List.of(
                line(1L, 4091.0837, 55.4710),
                line(2L, 1507.6956, 30.9047),
                line(3L, 1029.1065, 28.9249)));
        return snapshot;
    }

    private NpsCalculator.Line line(Long schemeId, double units, double nav) {
        NpsCalculator.Line line = new NpsCalculator.Line();
        line.setSchemeId(schemeId);
        line.setUnits(units);
        line.setNav(nav);
        return line;
    }
}
