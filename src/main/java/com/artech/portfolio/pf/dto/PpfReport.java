package com.artech.portfolio.pf.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * FIX_INCOME_V3 #4: the PPF yearly report. Each financial year adds its
 * deposits and the interest credited on 31 March, and the closing balance is
 * carried forward to the next year.
 */
@Data
public class PpfReport {

    private boolean configured;
    private String accountNumber;
    private String bankName;
    private String memberName;
    private String nominee;
    private String status;
    private LocalDate accountOpenDate;
    private LocalDate maturityDate;

    /** Day the first carried-forward balance belongs to. */
    private LocalDate openingDate;
    private double openingBalance;

    /** Selected year, for example 2026-2027. */
    private String financialYear;
    /** Selectable years, newest first. */
    private List<String> financialYears = new ArrayList<>();

    /** One row per financial year up to the selected year, oldest first. */
    private List<Row> years = new ArrayList<>();

    /** Sum over every row shown. */
    private double totalDeposits;
    private double totalInterest;
    private double closingBalance;

    /** Rate declared for the selected financial year. */
    private double interestRate;
    /** True when the selected year is not over yet, so its interest is a forecast. */
    private boolean interestForecast;

    @Data
    public static class Row {
        private String financialYear;
        private double openingBalance;
        private double deposits;
        private double interest;
        private double closingBalance;
        private boolean forecast;
    }
}
