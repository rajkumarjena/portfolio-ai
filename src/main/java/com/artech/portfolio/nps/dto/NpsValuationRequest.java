package com.artech.portfolio.nps.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * APY-NPS.md 6: what the valuation form sends - the recorded date, the total
 * contribution as per the statement, and each scheme's total units and NAV.
 */
@Data
public class NpsValuationRequest {

    private LocalDate valuationDate;
    private double totalContribution;
    private String notes;

    private List<Line> lines = new ArrayList<>();

    @Data
    public static class Line {
        private Long schemeId;
        private double units;
        private double nav;
    }
}
