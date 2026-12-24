package com.artech.portfolio.apy.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * APY-NPS.md 2: the APY report. It shows the total contribution so far, the
 * total value generated as of today, the year-wise growth and a custom date
 * range the client can compare.
 */
@Data
public class ApyReport {

    private boolean configured;

    private String pran;
    private String subscriberName;
    private LocalDate registrationDate;
    private String iraStatus;
    private String nomineeName;
    private String bankName;
    private String savingBankAccountNumber;
    private String apyBankName;
    private String apyBankBranch;
    private String apySpRegNo;
    private double pensionAmount;
    private double contributionAmount;
    private String periodicity;
    private double interestRate;
    private LocalDate contributionStartDate;

    /** The day the totals are worked out for, normally today. */
    private LocalDate asOn;

    /** Totals from the first contribution up to today. */
    private int totalContributions;
    private double totalContribution;
    private double currentValue;
    private double gain;

    /** Selected year, for example 2026-2027. */
    private String financialYear;
    /** Selectable years, newest first. */
    private List<String> financialYears = new ArrayList<>();

    /** One row per financial year up to the selected year, oldest first. */
    private List<Row> years = new ArrayList<>();

    /** Sum over the rows shown up to the selected year. */
    private double periodOpeningValue;
    private double periodContribution;
    private double periodGrowth;
    private double periodClosingValue;

    /** Optional custom range: how much went in and how much grew between two dates. */
    private LocalDate rangeFrom;
    private LocalDate rangeTo;
    private int rangeContributions;
    private double rangeOpeningValue;
    private double rangeContribution;
    private double rangeGrowth;
    private double rangeClosingValue;

    /** Every due contribution from the start date to today. */
    private List<ScheduleRow> schedule = new ArrayList<>();

    @Data
    public static class ScheduleRow {
        private LocalDate dueDate;
        private double amount;
    }

    @Data
    public static class Row {
        private String financialYear;
        private double openingValue;
        private double contributions;
        private double growth;
        private double closingValue;
        /** True when the year is not over yet, so the closing value is as of today. */
        private boolean inProgress;
    }
}
