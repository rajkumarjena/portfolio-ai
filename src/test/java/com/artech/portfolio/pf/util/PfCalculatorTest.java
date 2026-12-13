package com.artech.portfolio.pf.util;

import com.artech.portfolio.pf.dto.PpfForecast;
import com.artech.portfolio.pf.dto.PpfForecastRequest;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FIX_INCOME_V1: the financial-year label and the PPF 15-year lock-in are the
 * two rules the screens depend on.
 */
class PfCalculatorTest {

    @Test
    void financialYearStartsInApril() {
        assertEquals("2026-27", PfFinancialYear.label(LocalDate.of(2026, 12, 12)));
        assertEquals("2026-27", PfFinancialYear.label(LocalDate.of(2026, 4, 1)));
        assertEquals("2025-26", PfFinancialYear.label(LocalDate.of(2026, 3, 31)));
        assertEquals(LocalDate.of(2026, 4, 1),
                PfFinancialYear.start(LocalDate.of(2026, 12, 12)));
        assertEquals(LocalDate.of(2027, 3, 31),
                PfFinancialYear.end(LocalDate.of(2026, 12, 12)));
    }

    @Test
    void datesInTheSameFinancialYearMatch() {
        LocalDate reference = LocalDate.of(2026, 12, 12);
        assertTrue(PfFinancialYear.inSameFinancialYear(LocalDate.of(2026, 5, 1), reference));
        assertTrue(PfFinancialYear.inSameFinancialYear(LocalDate.of(2027, 3, 31), reference));
        assertFalse(PfFinancialYear.inSameFinancialYear(LocalDate.of(2026, 3, 31), reference));
    }

    @Test
    void ppfMaturesAfterFifteenYearsAndFiveYearExtensions() {
        LocalDate opening = LocalDate.of(2020, 4, 1);
        assertEquals(LocalDate.of(2035, 4, 1), PpfCalculator.maturityDate(opening, 0));
        assertEquals(LocalDate.of(2040, 4, 1), PpfCalculator.maturityDate(opening, 1));
        assertTrue(PpfCalculator.isMatured(LocalDate.of(2035, 4, 1), LocalDate.of(2035, 4, 1)));
        assertFalse(PpfCalculator.isMatured(LocalDate.of(2035, 4, 1), LocalDate.of(2035, 3, 31)));
    }

    @Test
    void forecastAddsTheYearlyDepositAndInterestUntil31March() {
        PpfForecastRequest request = new PpfForecastRequest();
        request.setDepositDate(LocalDate.of(2026, 4, 5));
        request.setAnnualDeposit(10000);
        request.setForecastYear(2031);

        PpfForecast forecast = PpfCalculator.forecast(
                request, 2977025, 7.1, LocalDate.of(2026, 12, 13));

        assertEquals(LocalDate.of(2031, 3, 31), forecast.getTargetDate());
        assertEquals(5, forecast.getRows().size());
        assertEquals("2026-27", forecast.getRows().get(0).getFinancialYear());
        // the first year has no deposit: 5 April 2026 is already inside the current balance
        assertEquals(0, forecast.getRows().get(0).getDeposit());
        assertEquals(4, forecast.getRows().stream()
                .filter(row -> row.getDeposit() > 0).count());
        assertEquals(40000, forecast.getTotalDeposits());
        assertEquals(4242601.68, forecast.getProjectedBalance(), 1.0);
    }

    @Test
    void forecastRejectsAYearInThePast() {
        PpfForecastRequest request = new PpfForecastRequest();
        request.setDepositDate(LocalDate.of(2026, 4, 5));
        request.setAnnualDeposit(10000);
        request.setForecastYear(2020);

        RuntimeException error = org.junit.jupiter.api.Assertions.assertThrows(
                RuntimeException.class,
                () -> PpfCalculator.forecast(request, 1000, 7.1, LocalDate.of(2026, 12, 13)));
        assertTrue(error.getMessage().contains("Forecast year"));
    }
}
