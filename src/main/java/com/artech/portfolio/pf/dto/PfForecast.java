package com.artech.portfolio.pf.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * FIX_INCOME_V3 #8: what the corpus can grow to when the client keeps
 * investing every month until a future date. The same model serves EPF and PPF.
 */
@Data
public class PfForecast {

    private LocalDate targetDate;
    private double startBalance;
    private double monthlyInvestment;
    private double interestRate;
    private int months;

    private double totalInvestments;
    private double totalInterest;
    private double projectedBalance;

    private List<Row> rows = new ArrayList<>();

    @Data
    public static class Row {
        private String financialYear;
        private double openingBalance;
        private double investments;
        private double interest;
        private double closingBalance;
        private boolean forecast;
    }
}
