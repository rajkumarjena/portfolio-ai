package com.artech.portfolio.pf.util;

import com.artech.portfolio.pf.dto.PpfReport;
import com.artech.portfolio.pf.entity.PpfAccount;
import com.artech.portfolio.pf.entity.PpfDeposit;
import com.artech.portfolio.pf.entity.PpfRate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * FIX_INCOME_V3 #4: the PPF yearly report.
 *
 * <p>Interest follows the PPF rule the bank applies: each month earns the
 * lowest balance held between the 5th and the last day of that month, at the
 * declared rate divided by 12. The sum is credited on 31 March, rounded down to
 * the rupee, and carried forward to the next financial year. A deposit made
 * after the 5th of a month does not earn interest for that month.</p>
 */
public final class PpfCalculator {

    private PpfCalculator() {
    }

    /** Maturity date of the account: the fed date, else 15 years after the open date. */
    public static LocalDate maturityDate(LocalDate accountOpenDate, LocalDate fedMaturityDate) {
        if (fedMaturityDate != null) {
            return fedMaturityDate;
        }
        return accountOpenDate == null ? null
                : accountOpenDate.plusYears(PfConstants.PPF_LOCK_IN_YEARS);
    }

    /** True when the lock-in is over on the given day. */
    public static boolean isMatured(LocalDate maturityDate, LocalDate today) {
        return maturityDate != null && !maturityDate.isAfter(today);
    }

    /** The rate that applies to a financial year: the newest one declared on or before its first day. */
    public static double interestRateFor(LocalDate financialYearStart, List<PpfRate> rates) {
        double rate = PfConstants.PPF_DEFAULT_INTEREST_RATE;
        if (rates == null) {
            return rate;
        }
        for (PpfRate row : rates) {
            if (row.getEffectiveDate() != null && !row.getEffectiveDate().isAfter(financialYearStart)) {
                rate = row.getInterestRate();
                break;
            }
        }
        return rate;
    }

    /**
     * Interest for one financial year: every month earns its lowest balance at
     * the yearly rate divided by 12. The total is rounded down to the rupee the
     * way the bank credits it.
     */
    public static double interestForYear(double openingBalance,
                                         List<PpfDeposit> yearDeposits,
                                         double ratePercent,
                                         LocalDate yearStart) {
        List<PpfDeposit> sorted = new ArrayList<>(yearDeposits == null ? List.of() : yearDeposits);
        sorted.sort(Comparator.comparing(PpfDeposit::getDepositDate,
                Comparator.nullsFirst(Comparator.naturalOrder())));

        double balance = openingBalance;
        double monthlyTotal = 0;
        int next = 0;
        for (int month = 0; month < 12; month++) {
            LocalDate monthStart = yearStart.plusMonths(month);
            LocalDate fifth = monthStart.withDayOfMonth(Math.min(5, monthStart.lengthOfMonth()));

            // A deposit on or before the 5th is part of the balance for this month.
            while (next < sorted.size()
                    && sorted.get(next).getDepositDate() != null
                    && !sorted.get(next).getDepositDate().isAfter(fifth)) {
                balance += sorted.get(next).getAmount();
                next++;
            }
            // Keep the paise until the year end, so the credited rupee matches the bank.
            monthlyTotal += balance * ratePercent / 100.0 / 12.0;

            // A later deposit starts to earn interest from the next month.
            LocalDate monthEnd = monthStart.withDayOfMonth(monthStart.lengthOfMonth());
            while (next < sorted.size()
                    && sorted.get(next).getDepositDate() != null
                    && !sorted.get(next).getDepositDate().isAfter(monthEnd)) {
                balance += sorted.get(next).getAmount();
                next++;
            }
        }
        return Math.floor(round2(monthlyTotal));
    }

    /**
     * Build the yearly report up to the selected financial year. The years
     * between the carried-forward day and the selected year are walked in
     * order, so the closing balance of one year is the opening of the next.
     * A year that is not over yet shows forecast interest at the declared rate.
     */
    public static PpfReport report(PpfAccount account,
                                   List<PpfDeposit> deposits,
                                   List<PpfRate> rates,
                                   String requestedYear,
                                   LocalDate today) {
        PpfReport report = new PpfReport();
        if (account == null) {
            return report;
        }
        report.setConfigured(true);
        report.setAccountNumber(account.getAccountNumber());
        report.setMemberName(account.getMemberName());
        report.setNominee(account.getNominee());
        report.setStatus(account.getStatus());
        report.setAccountOpenDate(account.getAccountOpenDate());
        LocalDate maturityDate = maturityDate(account.getAccountOpenDate(), account.getMaturityDate());
        report.setMaturityDate(maturityDate);

        LocalDate openingDate = account.getOpeningDate() != null ? account.getOpeningDate() : today;
        report.setOpeningDate(openingDate);
        report.setOpeningBalance(round2(account.getOpeningBalance()));

        LocalDate firstYearStart = PfFinancialYear.start(openingDate.plusDays(1));
        LocalDate lastYearStart = PfFinancialYear.start(today);
        for (LocalDate start = lastYearStart; !start.isBefore(firstYearStart); start = start.minusYears(1)) {
            report.getFinancialYears().add(PfFinancialYear.longLabel(start));
        }

        LocalDate selectedStart = PfFinancialYear.parseLongLabel(requestedYear);
        if (selectedStart == null || selectedStart.isBefore(firstYearStart)
                || selectedStart.isAfter(lastYearStart)) {
            selectedStart = lastYearStart;
        }
        report.setFinancialYear(PfFinancialYear.longLabel(selectedStart));

        List<PpfDeposit> sorted = new ArrayList<>(deposits == null ? List.of() : deposits);
        sorted.sort(Comparator.comparing(PpfDeposit::getDepositDate,
                Comparator.nullsFirst(Comparator.naturalOrder())));

        double balance = account.getOpeningBalance();
        double totalDeposits = 0;
        double totalInterest = 0;

        for (LocalDate yearStart = firstYearStart; !yearStart.isAfter(selectedStart);
             yearStart = yearStart.plusYears(1)) {
            LocalDate yearEnd = PfFinancialYear.end(yearStart);
            List<PpfDeposit> yearDeposits = new ArrayList<>();
            for (PpfDeposit row : sorted) {
                LocalDate date = row.getDepositDate();
                if (date != null && !date.isBefore(yearStart) && !date.isAfter(yearEnd)) {
                    yearDeposits.add(row);
                }
            }

            double rate = interestRateFor(yearStart, rates);
            double yearDepositTotal = round2(yearDeposits.stream()
                    .mapToDouble(PpfDeposit::getAmount).sum());
            double interest = interestForYear(balance, yearDeposits, rate, yearStart);
            double opening = round2(balance);
            balance = round2(balance + yearDepositTotal + interest);
            totalDeposits = round2(totalDeposits + yearDepositTotal);
            totalInterest = round2(totalInterest + interest);

            PpfReport.Row row = new PpfReport.Row();
            row.setFinancialYear(PfFinancialYear.longLabel(yearStart));
            row.setOpeningBalance(opening);
            row.setDeposits(yearDepositTotal);
            row.setInterest(interest);
            row.setClosingBalance(balance);
            row.setForecast(yearEnd.isAfter(today));
            report.getYears().add(row);

            if (yearStart.equals(selectedStart)) {
                report.setInterestRate(rate);
                report.setInterestForecast(yearEnd.isAfter(today));
            }
        }

        report.setTotalDeposits(totalDeposits);
        report.setTotalInterest(totalInterest);
        report.setClosingBalance(round2(balance));
        return report;
    }

    public static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
