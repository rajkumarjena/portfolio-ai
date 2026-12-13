package com.artech.portfolio.pf.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * FIX_INCOME_V2 #2-#13: one financial year of the EPF passbook, built from the
 * logged transactions and the declared interest rates the way the EPFO member
 * passbook prints it.
 */
@Data
public class EpfReport {

    private boolean configured;
    private String uan;
    private String employerName;
    private String memberName;

    /** Selected year, for example 2026-2027. */
    private String financialYear;
    /** Selectable years, newest first. */
    private List<String> financialYears = new ArrayList<>();

    /** "31/03/2026" - the day the carried-forward balances belong to. */
    private String openingAsOn;
    private double openingEmployee;
    private double openingEmployer;

    private List<Row> transactions = new ArrayList<>();

    /** Total Contributions for the year. */
    private double contributionEmployee;
    private double contributionEmployer;

    /** Total Transfer-Ins/VDRs for the year. */
    private double transferEmployee;
    private double transferEmployer;

    /** Total Withdrawals for the year. */
    private double withdrawalEmployee;
    private double withdrawalEmployer;

    /** "31/03/2027". */
    private String interestAsOn;
    /** True when the year is not over yet, so the interest is a forecast. */
    private boolean interestForecast;
    private double interestEmployee;
    private double interestEmployer;

    private double closingEmployee;
    private double closingEmployer;
    private double totalClosing;

    /** Interest credited from the opening balances up to this year. */
    private double totalInterest;
    /** Effective rate declared for this financial year. */
    private double interestRate;

    @Data
    public static class Row {
        /** Wage month, for example Mar-2026; empty for transfers and withdrawals. */
        private String wageMonth;
        private LocalDate transactionDate;
        /** CONTRIBUTION, TRANSFER_IN or WITHDRAWAL. */
        private String type;
        /** Passbook text, for example: Cont. for the Due-Month 202604. */
        private String particulars;
        private double employee;
        private double employer;
    }
}
