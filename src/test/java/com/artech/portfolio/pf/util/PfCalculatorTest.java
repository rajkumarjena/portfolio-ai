package com.artech.portfolio.pf.util;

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
    void ppfMaturityComesFromTheAccountOpenDateOrTheFedDate() {
        LocalDate opening = LocalDate.of(2020, 4, 1);
        assertEquals(LocalDate.of(2035, 4, 1), PpfCalculator.maturityDate(opening, null));
        assertEquals(LocalDate.of(2032, 1, 31),
                PpfCalculator.maturityDate(opening, LocalDate.of(2032, 1, 31)));
        assertTrue(PpfCalculator.isMatured(LocalDate.of(2035, 4, 1), LocalDate.of(2035, 4, 1)));
        assertFalse(PpfCalculator.isMatured(LocalDate.of(2035, 4, 1), LocalDate.of(2035, 3, 31)));
    }
}
