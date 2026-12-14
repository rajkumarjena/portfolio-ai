package com.artech.portfolio.pf.util;

import com.artech.portfolio.pf.dto.PfForecast;
import com.artech.portfolio.pf.dto.PfForecastRequest;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FIX_INCOME_V3 #8: the forecast adds the future monthly investment and the
 * monthly interest, and carries the balance from year to year.
 *
 * <p>The first row is the current financial year. Its opening balance is the
 * closing balance the report already shows, so that year's interest on the
 * existing corpus is inside it - only the new monthly investments earn interest
 * there. The current month's contribution is already logged, so the first
 * future contribution falls on the 1st of the next month.</p>
 */
class PfForecastCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);
    private static final double RATE = 8.25;

    @Test
    void theCurrentYearEarnsInterestOnTheNewContributionsOnly() {
        PfForecast forecast = PfForecastCalculator.forecast(100000,
                request(10000, RATE, "2027-12-31"), TODAY);

        // January to December 2027: the current month's contribution is already logged.
        assertEquals(12, forecast.getMonths());
        assertEquals(120000, forecast.getTotalInvestments(), 0.01);
        assertEquals(2, forecast.getRows().size());

        PfForecast.Row current = forecast.getRows().get(0);
        assertEquals("2026-2027", current.getFinancialYear());
        assertEquals(100000, current.getOpeningBalance(), 0.01);
        assertEquals(30000, current.getInvestments(), 0.01);
        // January's money earns from February: 10000 for February, 20000 for March.
        assertEquals(206.25, current.getInterest(), 0.01);
        assertEquals(130206.25, current.getClosingBalance(), 0.01);

        // No interest on the opening balance in the current year: the report
        // already holds the whole year's interest for it.
        assertEquals(100000 + 30000 + 206.25, current.getClosingBalance(), 0.01);

        PfForecast.Row next = forecast.getRows().get(1);
        assertEquals("2027-2028", next.getFinancialYear());
        assertEquals(current.getClosingBalance(), next.getOpeningBalance(), 0.01);
        assertTrue(next.getInterest() > current.getInterest());

        assertEquals(forecast.getStartBalance() + forecast.getTotalInvestments()
                + forecast.getTotalInterest(), forecast.getProjectedBalance(), 0.01);
    }

    @Test
    void theCurrentMonthGetsNoForecastContribution() {
        PfForecast forecast = PfForecastCalculator.forecast(100000,
                request(10000, RATE, "2027-01-31"), TODAY);

        // Only January 2027 is left: December 2026 is already logged.
        assertEquals(1, forecast.getMonths());
        assertEquals(10000, forecast.getTotalInvestments(), 0.01);
        assertEquals(1, forecast.getRows().size());
        assertEquals(0, forecast.getRows().get(0).getInterest(), 0.01);
        assertEquals(110000, forecast.getProjectedBalance(), 0.01);
    }

    @Test
    void aForecastMadeInMarchStartsInTheNextFinancialYear() {
        PfForecast forecast = PfForecastCalculator.forecast(100000,
                request(10000, RATE, "2027-12-31"), LocalDate.of(2027, 3, 10));

        assertEquals(9, forecast.getMonths());
        assertEquals(1, forecast.getRows().size());
        assertEquals("2027-2028", forecast.getRows().get(0).getFinancialYear());
        assertEquals(100000, forecast.getRows().get(0).getOpeningBalance(), 0.01);
        assertEquals(90000, forecast.getTotalInvestments(), 0.01);
    }

    @Test
    void aForecastDateInThePastIsRejected() {
        RuntimeException error = assertThrows(RuntimeException.class,
                () -> PfForecastCalculator.forecast(1000,
                        request(100, 7, "2026-01-31"), TODAY));
        assertTrue(error.getMessage().contains("after today"));
    }

    private PfForecastRequest request(double monthly, double rate, String date) {
        PfForecastRequest request = new PfForecastRequest();
        request.setMonthlyInvestment(monthly);
        request.setInterestRate(rate);
        request.setTargetDate(LocalDate.parse(date));
        return request;
    }
}
