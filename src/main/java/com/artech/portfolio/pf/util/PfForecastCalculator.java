package com.artech.portfolio.pf.util;

import com.artech.portfolio.pf.dto.PfForecast;
import com.artech.portfolio.pf.dto.PfForecastRequest;

import java.time.LocalDate;

/**
 * FIX_INCOME_V3 #8: grows the corpus month by month until the chosen future
 * date.
 *
 * <p>The start balance is the closing balance of the current financial year as
 * the report already shows it, so that year's interest on the existing corpus is
 * already inside it. The current month's contribution is also already logged, so
 * the first future contribution falls on the 1st of the next month. For the rest
 * of the current financial year only those new contributions earn interest;
 * from the next financial year on, the whole carried balance earns interest at
 * the future rate divided by 12. A contribution added in a month earns interest
 * from the next month, the same rule the EPF and PPF reports use.</p>
 */
public final class PfForecastCalculator {

    /** Guard so a bad date can never create thousands of rows. */
    private static final int MAX_MONTHS = 1200;

    private PfForecastCalculator() {
    }

    public static PfForecast forecast(double startBalance,
                                      PfForecastRequest request,
                                      LocalDate today) {
        if (request == null || request.getTargetDate() == null) {
            throw new RuntimeException("Forecast date is required");
        }
        if (request.getMonthlyInvestment() < 0) {
            throw new RuntimeException("Future monthly investment cannot be negative");
        }
        if (request.getInterestRate() < 0 || request.getInterestRate() > 100) {
            throw new RuntimeException("Future interest rate must be between 0 and 100");
        }
        if (!request.getTargetDate().isAfter(today)) {
            throw new RuntimeException("Forecast date must be after today");
        }
        if (request.getTargetDate().isAfter(today.plusYears(100))) {
            throw new RuntimeException("Forecast date cannot be more than 100 years away");
        }

        PfForecast forecast = new PfForecast();
        forecast.setTargetDate(request.getTargetDate());
        forecast.setStartBalance(round2(startBalance));
        forecast.setMonthlyInvestment(request.getMonthlyInvestment());
        forecast.setInterestRate(request.getInterestRate());

        double monthRate = request.getInterestRate() / 100.0 / 12.0;
        double balance = startBalance;
        double totalInvestments = 0;
        double totalInterest = 0;
        int months = 0;

        // This month's contribution is already logged, so the forecast adds
        // money from the 1st of the next month.
        LocalDate currentYearStart = PfFinancialYear.start(today);
        LocalDate month = today.withDayOfMonth(1).plusMonths(1);
        LocalDate lastMonth = request.getTargetDate().withDayOfMonth(1);

        // Money the forecast itself puts into the current financial year. Only
        // this money earns interest there, because the rest of that year's
        // interest is already in the start balance.
        double newMoneyThisYear = 0;

        while (!month.isAfter(lastMonth) && months < MAX_MONTHS) {
            LocalDate yearStart = PfFinancialYear.start(month);
            PfForecast.Row row = null;
            for (PfForecast.Row existing : forecast.getRows()) {
                if (existing.getFinancialYear().equals(PfFinancialYear.longLabel(yearStart))) {
                    row = existing;
                    break;
                }
            }
            if (row == null) {
                row = new PfForecast.Row();
                row.setFinancialYear(PfFinancialYear.longLabel(yearStart));
                row.setOpeningBalance(round2(balance));
                row.setForecast(true);
                forecast.getRows().add(row);
            }

            boolean currentYear = yearStart.equals(currentYearStart);
            double interest = round2((currentYear ? newMoneyThisYear : balance) * monthRate);
            balance = round2(balance + interest);
            totalInterest = round2(totalInterest + interest);

            // The monthly investment comes in on the 1st and earns from the
            // next month, so it is added after this month's interest.
            balance = round2(balance + request.getMonthlyInvestment());
            totalInvestments = round2(totalInvestments + request.getMonthlyInvestment());
            if (currentYear) {
                newMoneyThisYear = round2(newMoneyThisYear + request.getMonthlyInvestment());
            }

            row.setInterest(round2(row.getInterest() + interest));
            row.setInvestments(round2(row.getInvestments() + request.getMonthlyInvestment()));
            row.setClosingBalance(round2(balance));
            months++;

            month = month.plusMonths(1);
        }

        forecast.setMonths(months);
        forecast.setTotalInvestments(totalInvestments);
        forecast.setTotalInterest(totalInterest);
        forecast.setProjectedBalance(round2(balance));
        return forecast;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
