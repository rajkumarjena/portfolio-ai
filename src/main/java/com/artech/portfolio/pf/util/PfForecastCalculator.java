package com.artech.portfolio.pf.util;

import com.artech.portfolio.pf.dto.PfForecast;
import com.artech.portfolio.pf.dto.PfForecastRequest;

import java.time.LocalDate;

/**
 * FIX_INCOME_V3 #8: grows the current corpus month by month until the chosen
 * future date. Each month credits interest at the future rate divided by 12 on
 * the month's opening balance, and the future monthly investment is added at
 * the month end, so it earns interest from the next month.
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

        LocalDate month = today.withDayOfMonth(1);

        while (!month.isAfter(request.getTargetDate()) && months < MAX_MONTHS) {
            LocalDate yearStart = PfFinancialYear.start(month);
            PfForecast.Row row = null;
            for (PfForecast.Row existing : forecast.getRows()) {
                if (existing.getFinancialYear().equals(PfFinancialYear.longLabel(yearStart))) {
                    row = existing;
                    break;
                }
            }
            boolean newYear = row == null;
            if (newYear) {
                row = new PfForecast.Row();
                row.setFinancialYear(PfFinancialYear.longLabel(yearStart));
                row.setOpeningBalance(round2(balance));
                row.setForecast(true);
                forecast.getRows().add(row);
            }

            double interest = round2(balance * monthRate);
            balance = round2(balance + interest + request.getMonthlyInvestment());
            totalInterest = round2(totalInterest + interest);
            totalInvestments = round2(totalInvestments + request.getMonthlyInvestment());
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
