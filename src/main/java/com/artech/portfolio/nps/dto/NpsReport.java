package com.artech.portfolio.nps.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * APY-NPS.md 6-10: the NPS report. It values the holding as of a chosen date
 * with the latest recorded units and NAV, adds later monthly contributions at
 * that NAV, compares the recorded dates and projects the value at the fed
 * XIRR %.
 */
@Data
public class NpsReport {

    private boolean configured;

    private String pran;
    private String subscriberName;
    private String popName;
    private String tierStatus;
    private String investmentOption;
    private String nomineeName;
    private double nomineePercentage;
    private double monthlyContribution;
    private LocalDate contributionStartDate;
    private double xirrPercent;

    /** The day the holding is valued for. */
    private LocalDate reportDate;
    /** The recorded valuation date whose units and NAV are used, if any. */
    private LocalDate valuationDate;
    /** True when no valuation was recorded on or before the report date. */
    private boolean noValuationYet;
    /** Number of monthly contributions after the recorded valuation date. */
    private int laterContributions;

    private double totalContribution;
    private double currentValue;
    private double gain;
    private double gainPercent;

    /** Scheme-wise rows: units, NAV, value, return on the allocated contribution. */
    private List<SchemeRow> schemes = new ArrayList<>();

    /** Recorded valuation dates the report can be shown for, newest first. */
    private List<LocalDate> valuationDates = new ArrayList<>();

    /** All recorded dates with their value, newest first - the time-to-time comparison. */
    private List<HistoryRow> history = new ArrayList<>();

    /** Projection at the fed XIRR % to a future date, when one is asked for. */
    private LocalDate targetDate;
    private int projectionMonths;
    private double projectedValue;
    /** Monthly amount added during the projection (the entered one or the account default). */
    private double projectionMonthlyContribution;
    private double futureContribution;
    private double totalContributionAtProjection;

    @Data
    public static class SchemeRow {
        private Long schemeId;
        private String schemeName;
        private double contributionPercent;
        /** Units held as on the report date, recorded plus bought later. */
        private double units;
        /** NAV used for the valuation. */
        private double nav;
        /** Units added by the monthly contributions after the recorded date. */
        private double laterUnits;
        private double value;
        private double allocatedContribution;
        private double gain;
        private double returnPercent;
    }

    @Data
    public static class HistoryRow {
        private LocalDate valuationDate;
        private double totalContribution;
        private double value;
        private double gain;
    }
}
