package com.artech.portfolio.pf.util;

import java.time.LocalDate;

/**
 * FIX_INCOME_V1: Indian financial year runs from 1 April to 31 March.
 *
 * <p>Used for the PPF yearly deposit limit and for the EPF annual interest
 * credit rows, so every screen labels the same year the same way.</p>
 */
public final class PfFinancialYear {

    private PfFinancialYear() {
    }

    /** First calendar year of the financial year that contains the date. */
    public static int startYear(LocalDate date) {
        return date.getMonthValue() >= 4 ? date.getYear() : date.getYear() - 1;
    }

    /** Label such as 2026-27 for a date inside that financial year. */
    public static String label(LocalDate date) {
        int start = startYear(date);
        return start + "-" + String.format("%02d", (start + 1) % 100);
    }

    /** Label such as 2026-2027, the form the EPF passbook prints. */
    public static String longLabel(LocalDate date) {
        int start = startYear(date);
        return start + "-" + (start + 1);
    }

    /** First April of a label such as 2026-2027; null when it cannot be read. */
    public static LocalDate parseLongLabel(String label) {
        if (label == null || label.trim().length() < 4) {
            return null;
        }
        try {
            return LocalDate.of(Integer.parseInt(label.trim().substring(0, 4)), 4, 1);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static LocalDate start(LocalDate date) {
        return LocalDate.of(startYear(date), 4, 1);
    }

    public static LocalDate end(LocalDate date) {
        return LocalDate.of(startYear(date) + 1, 3, 31);
    }

    /** True when both dates fall in the same financial year. */
    public static boolean inSameFinancialYear(LocalDate date, LocalDate reference) {
        return date != null
                && !date.isBefore(start(reference))
                && !date.isAfter(end(reference));
    }
}
