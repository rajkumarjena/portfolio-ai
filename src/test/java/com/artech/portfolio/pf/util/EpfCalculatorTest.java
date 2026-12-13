package com.artech.portfolio.pf.util;

import com.artech.portfolio.pf.dto.EpfReport;
import com.artech.portfolio.pf.entity.EpfAccount;
import com.artech.portfolio.pf.entity.EpfContribution;
import com.artech.portfolio.pf.entity.EpfRate;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FIX_INCOME_V2: the monthly sync pattern and the member passbook report.
 */
class EpfCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);

    @Test
    void syncDatesRunMonthlyFromTheNextMonthToToday() {
        List<LocalDate> dates = EpfCalculator.monthlyDatesAfter(
                LocalDate.of(2025, 1, 1), LocalDate.of(2025, 4, 15));

        assertEquals(3, dates.size());
        assertEquals(LocalDate.of(2025, 2, 1), dates.get(0));
        assertEquals(LocalDate.of(2025, 4, 1), dates.get(2));
    }

    @Test
    void syncDatesKeepTheDayInsideShortMonths() {
        List<LocalDate> dates = EpfCalculator.monthlyDatesAfter(
                LocalDate.of(2025, 1, 31), LocalDate.of(2025, 3, 31));

        assertEquals(List.of(LocalDate.of(2025, 2, 28), LocalDate.of(2025, 3, 31)), dates);
    }

    @Test
    void syncDatesStopWhenTheLastContributionIsToday() {
        assertTrue(EpfCalculator.monthlyDatesAfter(TODAY, TODAY).isEmpty());
    }

    @Test
    void reportCarriesTheOpeningBalancesAndAddsEveryTransaction() {
        EpfReport report = EpfCalculator.report(account(), rows(), rates(), "2026-2027", TODAY);

        assertEquals("2026-2027", report.getFinancialYear());
        assertEquals(List.of("2026-2027"), report.getFinancialYears());
        assertEquals("31/03/2026", report.getOpeningAsOn());
        assertEquals(100000, report.getOpeningEmployee(), 0.001);
        assertEquals(50000, report.getOpeningEmployer(), 0.001);
        assertEquals(3, report.getTransactions().size());
        assertEquals("Apr-2026", report.getTransactions().get(2).getWageMonth());
        assertEquals("Cont. for the Due-Month 202604",
                report.getTransactions().get(2).getParticulars());

        assertEquals(5000, report.getContributionEmployee(), 0.001);
        assertEquals(2000, report.getContributionEmployer(), 0.001);
        assertEquals(10000, report.getTransferEmployee(), 0.001);
        assertEquals(5000, report.getTransferEmployer(), 0.001);
        assertEquals(1000, report.getWithdrawalEmployee(), 0.001);
        assertEquals(500, report.getWithdrawalEmployer(), 0.001);

        assertEquals(8.25, report.getInterestRate(), 0.001);
        assertTrue(report.isInterestForecast());
        assertEquals("31/03/2027", report.getInterestAsOn());
        // Monthly running balance: each month earns opening balance * 8.25% / 12.
        assertEquals(9116, report.getInterestEmployee(), 0.01);
        assertEquals(4523, report.getInterestEmployer(), 0.01);
        assertEquals(123116, report.getClosingEmployee(), 0.01);
        assertEquals(61023, report.getClosingEmployer(), 0.01);
        assertEquals(184139, report.getTotalClosing(), 0.01);
    }

    @Test
    void thePassbookInterestMatchesTheEpfoAnnualFigure() {
        EpfAccount account = new EpfAccount();
        account.setUan("100297888453");
        account.setOpeningDate(LocalDate.of(2025, 3, 31));
        account.setOpeningEmployeeBalance(1874356);
        account.setOpeningEmployerBalance(0);

        List<EpfContribution> monthly = new ArrayList<>();
        for (int month = 4; month <= 12; month++) {
            monthly.add(row(LocalDate.of(2025, month, 1), "CONTRIBUTION", 20668, 0, 0));
        }
        for (int month = 1; month <= 3; month++) {
            monthly.add(row(LocalDate.of(2026, month, 1), "CONTRIBUTION", 20668, 0, 0));
        }
        List<EpfRate> rates = List.of(rate(LocalDate.of(2025, 4, 1), 8.25));

        EpfReport report = EpfCalculator.report(account, monthly, rates, "2025-2026", TODAY);

        assertEquals(12886.20 + 13028.29 + 13170.38 + 13312.48 + 13454.57 + 13596.66
                + 13738.75 + 13880.84 + 14022.94 + 14165.03 + 14307.12 + 14449.22,
                164012.48, 0.01);
        assertEquals(164012, report.getInterestEmployee(), 0.01);
        assertEquals(2286384, report.getClosingEmployee(), 0.01);
        assertFalse(report.isInterestForecast());
    }

    @Test
    void aClosedYearUsesTheRateDeclaredForThatYear() {
        EpfAccount account = account();
        account.setOpeningDate(LocalDate.of(2025, 3, 31));
        account.setOpeningEmployeeBalance(100000);
        account.setOpeningEmployerBalance(50000);

        EpfReport report = EpfCalculator.report(account, List.of(), rates(), "2025-2026", TODAY);

        assertEquals(8.10, report.getInterestRate(), 0.001);
        assertFalse(report.isInterestForecast());
        assertEquals(8100, report.getInterestEmployee(), 0.01);
        assertEquals(4050, report.getInterestEmployer(), 0.01);
    }

    @Test
    void theRateThatStartsOnTheFirstDayOfTheYearApplies() {
        List<EpfRate> rates = rates();
        assertEquals(8.10, EpfCalculator.interestRateFor(LocalDate.of(2025, 4, 1), rates), 0.001);
        assertEquals(8.25, EpfCalculator.interestRateFor(LocalDate.of(2026, 4, 1), rates), 0.001);
        assertEquals(8.25, EpfCalculator.interestRateFor(LocalDate.of(2029, 4, 1), rates), 0.001);
        assertEquals(PfConstants.EPF_DEFAULT_INTEREST_RATE,
                EpfCalculator.interestRateFor(LocalDate.of(2023, 4, 1), rates), 0.001);
    }

    @Test
    void interestAddsUpAcrossTheYears() {
        EpfAccount account = account();
        account.setOpeningDate(LocalDate.of(2024, 3, 31));
        account.setOpeningEmployeeBalance(100000);
        account.setOpeningEmployerBalance(0);

        EpfReport report = EpfCalculator.report(account, List.of(), rates(), "2026-2027", TODAY);

        assertEquals(List.of("2026-2027", "2025-2026", "2024-2025"), report.getFinancialYears());
        // Each year credits monthly opening balance * rate / 12, rounded down.
        assertEquals(126496, report.getClosingEmployee(), 0.01);
        assertEquals(26496, report.getTotalInterest(), 0.01);
    }

    private EpfAccount account() {
        EpfAccount account = new EpfAccount();
        account.setUan("100297888453");
        account.setEmployerName("CAPGEMINI TECHNOLOGY SERVICES INDIA LTD");
        account.setOpeningDate(LocalDate.of(2026, 3, 31));
        account.setOpeningEmployeeBalance(100000);
        account.setOpeningEmployerBalance(50000);
        return account;
    }

    private List<EpfContribution> rows() {
        List<EpfContribution> rows = new ArrayList<>();
        rows.add(row(LocalDate.of(2026, 5, 1), "CONTRIBUTION", 5000, 2000, 0));
        rows.add(row(LocalDate.of(2026, 7, 10), "TRANSFER_IN", 10000, 5000, 0));
        rows.add(row(LocalDate.of(2026, 11, 1), "WITHDRAWAL", 1000, 500, 0));
        return rows;
    }

    private EpfContribution row(LocalDate date, String type,
                                double employee, double employer, double vpf) {
        EpfContribution row = new EpfContribution();
        row.setContributionDate(date);
        row.setTransactionType(type);
        row.setEmployeeShare(employee);
        row.setEmployerShare(employer);
        row.setVpf(vpf);
        return row;
    }

    private List<EpfRate> rates() {
        return List.of(rate(LocalDate.of(2026, 4, 1), 8.25),
                rate(LocalDate.of(2024, 4, 1), 8.10));
    }

    private EpfRate rate(LocalDate effectiveDate, double value) {
        EpfRate rate = new EpfRate();
        rate.setEffectiveDate(effectiveDate);
        rate.setInterestRate(value);
        return rate;
    }
}
