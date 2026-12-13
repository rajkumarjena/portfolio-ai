package com.artech.portfolio.pf.util;

import com.artech.portfolio.pf.dto.PpfForecast;
import com.artech.portfolio.pf.dto.PpfForecastRequest;

import java.time.LocalDate;

/**
 * FIX_INCOME_V1 PPF 15-year lock-in: the account matures 15 years after the
 * opening date and continues in five-year blocks when it is extended.
 */
public final class PpfCalculator {

    private PpfCalculator() {
    }

    /** Maturity date for the account, extension blocks included. */
    public static LocalDate maturityDate(LocalDate openingDate, int extensionBlocks) {
        if (openingDate == null) {
            return null;
        }
        int safeBlocks = Math.max(0, extensionBlocks);
        return openingDate.plusYears(
                PfConstants.PPF_LOCK_IN_YEARS
                        + (long) safeBlocks * PfConstants.PPF_EXTENSION_YEARS);
    }

    /** True when the lock-in is over on the given day. */
    public static boolean isMatured(LocalDate maturityDate, LocalDate today) {
        return maturityDate != null && !maturityDate.isAfter(today);
    }

    /**
     * Balance on 31 March of the given year when the same amount is deposited
     * on the chosen day of the year, every year from now.
     *
     * <p>Simple model: at the end of each financial year the bank credits
     * interest on the whole balance at the account rate. A deposit that is
     * already in the current balance (its date is not after today) is not added
     * again.</p>
     */
    public static PpfForecast forecast(PpfForecastRequest request,
                                       double openingBalance,
                                       double interestRate,
                                       LocalDate today) {
        if (request == null || request.getDepositDate() == null) {
            throw new RuntimeException("Deposit date is required");
        }
        if (request.getAnnualDeposit() < 0) {
            throw new RuntimeException("Yearly deposit cannot be negative");
        }
        if (request.getForecastYear() < today.getYear()
                || request.getForecastYear() > today.getYear() + 100) {
            throw new RuntimeException("Forecast year must be between "
                    + today.getYear() + " and " + (today.getYear() + 100));
        }

        LocalDate targetDate = LocalDate.of(request.getForecastYear(), 3, 31);
        LocalDate depositPattern = request.getDepositDate();

        PpfForecast forecast = new PpfForecast();
        forecast.setTargetDate(targetDate);
        forecast.setDepositDate(depositPattern);
        forecast.setAnnualDeposit(request.getAnnualDeposit());
        forecast.setOpeningBalance(openingBalance);
        forecast.setInterestRate(interestRate);

        double balance = openingBalance;
        double totalDeposits = 0;
        double totalInterest = 0;

        LocalDate financialYearEnd = PfFinancialYear.end(today);
        while (!financialYearEnd.isAfter(targetDate)) {
            int financialYearStart = financialYearEnd.getYear() - 1;
            LocalDate depositDate = depositDateInYear(depositPattern, financialYearStart);

            // A deposit already in the balance is not added again.
            double deposit = 0;
            if (!depositDate.isBefore(LocalDate.of(financialYearStart, 4, 1))
                    && !depositDate.isAfter(financialYearEnd)
                    && depositDate.isAfter(today)) {
                deposit = request.getAnnualDeposit();
            }

            balance = round2(balance + deposit);
            double interest = round2(balance * interestRate / 100.0);
            balance = round2(balance + interest);
            totalDeposits = round2(totalDeposits + deposit);
            totalInterest = round2(totalInterest + interest);

            PpfForecast.Row row = new PpfForecast.Row();
            row.setFinancialYear(PfFinancialYear.label(LocalDate.of(financialYearStart, 4, 1)));
            row.setDepositDate(deposit > 0 ? depositDate : null);
            row.setDeposit(deposit);
            row.setInterest(interest);
            row.setClosingBalance(balance);
            forecast.getRows().add(row);

            financialYearEnd = financialYearEnd.plusYears(1);
        }

        forecast.setTotalDeposits(totalDeposits);
        forecast.setTotalInterest(totalInterest);
        forecast.setProjectedBalance(balance);
        return forecast;
    }

    /** The same day and month in the given financial year, kept inside the month. */
    private static LocalDate depositDateInYear(LocalDate pattern, int financialYearStart) {
        int day = Math.min(pattern.getDayOfMonth(),
                LocalDate.of(financialYearStart, pattern.getMonthValue(), 1).lengthOfMonth());
        return LocalDate.of(financialYearStart, pattern.getMonthValue(), day);
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
