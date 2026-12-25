package com.artech.portfolio.smallcase.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class SmallcaseRealizedRequest {
    private LocalDate asOfDate;
    private BigDecimal amount;
    private String notes;
}
