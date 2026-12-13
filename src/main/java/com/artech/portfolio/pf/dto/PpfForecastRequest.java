package com.artech.portfolio.pf.dto;

import lombok.Data;

import java.time.LocalDate;

/**
 * FIX_INCOME_V1: what the PPF forecast form sends - the yearly deposit date,
 * the yearly amount and the 31 March year to project up to.
 */
@Data
public class PpfForecastRequest {

    private LocalDate depositDate;
    private double annualDeposit;
    private int forecastYear;
}
