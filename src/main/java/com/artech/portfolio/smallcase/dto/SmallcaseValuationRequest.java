package com.artech.portfolio.smallcase.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class SmallcaseValuationRequest {
    private Long investorId;
    private LocalDate asOfDate;
    private BigDecimal marketValue;
    private String notes;
}
