package com.artech.portfolio.pf.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * FIX_INCOME_V1: the PPF forecast - the balance on 31 March of the chosen year
 * when the same amount is deposited before 5 April every year.
 */
@Data
public class PpfForecast {

    private LocalDate targetDate;
    private LocalDate depositDate;
    private double annualDeposit;
    private double openingBalance;
    private double interestRate;

    private double totalDeposits;
    private double totalInterest;
    private double projectedBalance;

    private List<Row> rows = new ArrayList<>();

    @Data
    public static class Row {
        private String financialYear;
        private LocalDate depositDate;
        private double deposit;
        private double interest;
        private double closingBalance;
    }
}
