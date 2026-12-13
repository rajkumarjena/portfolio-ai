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
 */
class PfForecastCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);

    @Test
    void theForecastAddsTheMonthlyInvestmentAndInterestUntilTheFutureDate() {
        PfForecast forecast = PfForecastCalculator.forecast(100000,
                request(10000, 8.25, "2027-12-31"), TODAY);

        assertEquals(13, forecast.getMonths());
        assertEquals(130000, forecast.getTotalInvestments(), 0.01);
        assertEquals(2, forecast.getRows().size());
        assertEquals("2026-2027", forecast.getRows().get(0).getFinancialYear());
        assertTrue(forecast.getProjectedBalance() > 230000);
        assertEquals(forecast.getStartBalance() + forecast.getTotalInvestments()
                + forecast.getTotalInterest(), forecast.getProjectedBalance(), 0.01);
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
