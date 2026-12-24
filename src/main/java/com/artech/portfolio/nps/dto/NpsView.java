package com.artech.portfolio.nps.dto;

import com.artech.portfolio.nps.entity.NpsScheme;
import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * APY-NPS.md 2-7: the NPS entry pages view - the account header, the schemes
 * with their contribution %, and every recorded valuation with its units and
 * NAV. Shared by the setup page and the valuation page.
 */
@Data
public class NpsView {

    private boolean configured;

    private String pran;
    private LocalDate pranGeneratedDate;
    private String memberName;
    private String popName;
    private String popRegNo;
    private String corporateName;
    private String corporateNo;
    private String tierStatus;
    private String investmentOption;
    private String nomineeName;
    private double nomineePercentage;
    private double monthlyContribution;
    private LocalDate contributionStartDate;
    private double xirrPercent;
    private String notes;

    private List<NpsScheme> schemes = new ArrayList<>();
    private List<ValuationRow> valuations = new ArrayList<>();

    @Data
    public static class ValuationRow {
        private Long id;
        private LocalDate valuationDate;
        private double totalContribution;
        private String notes;
        private double value;
        private List<LineRow> lines = new ArrayList<>();
    }

    @Data
    public static class LineRow {
        private Long schemeId;
        private String schemeName;
        private double units;
        private double nav;
        private double value;
    }
}
