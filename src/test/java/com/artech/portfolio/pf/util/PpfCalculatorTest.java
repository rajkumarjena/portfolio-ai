package com.artech.portfolio.pf.util;

import com.artech.portfolio.pf.dto.PpfReport;
import com.artech.portfolio.pf.entity.PpfAccount;
import com.artech.portfolio.pf.entity.PpfDeposit;
import com.artech.portfolio.pf.entity.PpfRate;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FIX_INCOME_V3 #4: the PPF report follows the bank statement - the lowest
 * balance between the 5th and the last day of each month, a yearly credit on
 * 31 March, and the closing balance carried into the next year.
 */
class PpfCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);

    @Test
    void theReportMatchesTheBankStatementFigures() {
        PpfAccount account = account(LocalDate.of(2025, 3, 31), 2778268);
        List<PpfDeposit> deposits = List.of(
                deposit(LocalDate.of(2026, 3, 7), 1000),
                deposit(LocalDate.of(2026, 6, 12), 500));
        List<PpfRate> rates = List.of(rate(LocalDate.of(2025, 4, 1), 7.1));

        PpfReport report = PpfCalculator.report(account, deposits, rates, "2026-2027", TODAY);

        assertEquals(List.of("2026-2027", "2025-2026"), report.getFinancialYears());
        assertEquals(2, report.getYears().size());

        // FY 2025-26: 27,78,268 * 7.1% = 1,97,257.03 -> 1,97,257, the statement figure.
        PpfReport.Row first = report.getYears().get(0);
        assertEquals("2025-2026", first.getFinancialYear());
        assertEquals(2778268, first.getOpeningBalance(), 0.01);
        assertEquals(1000, first.getDeposits(), 0.01);
        assertEquals(197257, first.getInterest(), 0.01);
        assertEquals(2976525, first.getClosingBalance(), 0.01);
        assertFalse(first.isForecast());

        // FY 2026-27 is not over, so its interest is a forecast at 7.1%.
        PpfReport.Row second = report.getYears().get(1);
        assertEquals(2976525, second.getOpeningBalance(), 0.01);
        assertEquals(500, second.getDeposits(), 0.01);
        // Whole year forecast at 7.1%; the June deposit earns from July on.
        assertEquals(211359, second.getInterest(), 0.01);
        assertEquals(3188384, second.getClosingBalance(), 0.01);
        assertTrue(second.isForecast());

        assertEquals(1500, report.getTotalDeposits(), 0.01);
        assertEquals(408616, report.getTotalInterest(), 0.01);
        assertEquals(3188384, report.getClosingBalance(), 0.01);
        assertEquals(7.1, report.getInterestRate(), 0.001);
    }

    @Test
    void aDepositAfterTheFifthDoesNotEarnInterestForThatMonth() {
        PpfAccount account = account(LocalDate.of(2026, 3, 31), 100000);
        List<PpfRate> rates = List.of(rate(LocalDate.of(2026, 4, 1), 7.1));

        PpfReport report = PpfCalculator.report(account,
                List.of(deposit(LocalDate.of(2026, 6, 20), 50000)), rates, "2026-2027", TODAY);

        // 12 months on 1,00,000; the June deposit earns from July to March.
        double expected = Math.floor(PpfCalculator.round2(
                100000 * 0.071 + 50000 * 0.071 / 12.0 * 9));
        assertEquals(expected, report.getYears().get(0).getInterest(), 0.01);
        assertEquals(100000 + 50000 + expected, report.getYears().get(0).getClosingBalance(), 0.01);
    }

    @Test
    void eachYearUsesTheRateDeclaredOnOrBeforeItsFirstDay() {
        PpfAccount account = account(LocalDate.of(2022, 3, 31), 100000);
        List<PpfRate> rates = List.of(rate(LocalDate.of(2025, 4, 1), 7.1),
                rate(LocalDate.of(2022, 4, 1), 7.0));

        PpfReport report = PpfCalculator.report(account, List.of(), rates, "2025-2026", TODAY);

        assertEquals(4, report.getYears().size());
        assertEquals(7000, report.getYears().get(0).getInterest(), 0.01);
        assertEquals(122504, report.getYears().get(2).getClosingBalance(), 0.01);
        assertEquals(8697, report.getYears().get(3).getInterest(), 0.01);
        assertEquals(131201, report.getClosingBalance(), 0.01);
        assertEquals(7.1, report.getInterestRate(), 0.001);
    }

    @Test
    void maturityDateFallsBackToFifteenYearsAfterTheOpenDate() {
        PpfAccount account = account(LocalDate.of(2025, 3, 31), 0);
        account.setAccountOpenDate(LocalDate.of(2011, 1, 31));

        assertEquals(LocalDate.of(2026, 1, 31),
                PpfCalculator.maturityDate(account.getAccountOpenDate(), null));
        assertTrue(PpfCalculator.isMatured(LocalDate.of(2026, 1, 31), TODAY));
        assertFalse(PpfCalculator.isMatured(LocalDate.of(2027, 1, 31), TODAY));
        assertNull(PpfCalculator.maturityDate(null, null));
    }

    @Test
    void theReportStartsAtTheCarriedForwardDay() {
        PpfAccount account = account(LocalDate.of(2026, 3, 31), 500000);

        PpfReport report = PpfCalculator.report(account, List.of(),
                List.of(rate(LocalDate.of(2026, 4, 1), 7.1)), "2026-2027", TODAY);

        assertEquals(1, report.getFinancialYears().size());
        assertEquals(LocalDate.of(2026, 3, 31), report.getOpeningDate());
        assertEquals(500000, report.getOpeningBalance(), 0.01);
        assertEquals(35500, report.getYears().get(0).getInterest(), 0.01);
    }

    private PpfAccount account(LocalDate openingDate, double openingBalance) {
        PpfAccount account = new PpfAccount();
        account.setAccountNumber("31607816351");
        account.setOpeningDate(openingDate);
        account.setOpeningBalance(openingBalance);
        account.setAccountOpenDate(LocalDate.of(2011, 1, 31));
        return account;
    }

    private PpfDeposit deposit(LocalDate date, double amount) {
        PpfDeposit row = new PpfDeposit();
        row.setDepositDate(date);
        row.setAmount(amount);
        return row;
    }

    private PpfRate rate(LocalDate effectiveDate, double value) {
        PpfRate rate = new PpfRate();
        rate.setEffectiveDate(effectiveDate);
        rate.setInterestRate(value);
        return rate;
    }
}
