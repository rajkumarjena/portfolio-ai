package com.artech.portfolio.pf.dto;

import lombok.Data;

import java.time.LocalDate;

/**
 * FIX_INCOME_V3 #8: the three forecast inputs - future monthly investment,
 * future interest rate and the future date to project up to.
 */
@Data
public class PfForecastRequest {

    private double monthlyInvestment;
    private double interestRate;
    private LocalDate targetDate;
}
