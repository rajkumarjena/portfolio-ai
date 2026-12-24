package com.artech.portfolio.nps.util;

import com.artech.portfolio.nps.dto.NpsReport;
import com.artech.portfolio.nps.entity.NpsAccount;
import com.artech.portfolio.nps.entity.NpsScheme;
import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * APY-NPS.md 5-10: the NPS valuation.
 *
 * <p>As of the report date the newest recorded valuation on or before that day
 * gives each scheme's total units and its NAV. Every monthly contribution after
 * that recorded date buys units at that last NAV (contribution x scheme % /
 * NAV). When the new date has its own recorded units and NAV, the actual
 * figures replace the estimate. The XIRR % fed by the client projects the
 * value to a future date.</p>
 */
public final class NpsCalculator {

    private NpsCalculator() {
    }

    /** One recorded valuation date, ready for the calculation. */
    @Data
    public static class Snapshot {
        private LocalDate date;
        private double totalContribution;
        private List<Line> lines = new ArrayList<>();
    }

    @Data
    public static class Line {
        private Long schemeId;
        private double units;
        private double nav;
    }

    /** Number of monthly contributions from start up to and including until. */
    public static int contributionCount(LocalDate start, LocalDate until) {
        if (start == null || until == null || start.isAfter(until)) {
            return 0;
        }
        int months = (until.getYear() - start.getYear()) * 12
                + (until.getMonthValue() - start.getMonthValue());
        LocalDate date = start.plusMonths(months);
        if (date.isAfter(until)) {
            months--;
        }
        return months + 1;
    }

    public static NpsReport report(NpsAccount account,
                                   List<NpsScheme> schemes,
                                   List<Snapshot> snapshots,
                                   LocalDate reportDate,
                                   LocalDate targetDate,
                                   LocalDate today) {
        return report(account, schemes, snapshots, reportDate, targetDate, today, null);
    }

    /**
     * Same as the six-argument report. When projectionMonthly is given and is
     * more than zero, the future projection adds that monthly amount instead of
     * the account's monthly contribution.
     */
    public static NpsReport report(NpsAccount account,
                                   List<NpsScheme> schemes,
                                   List<Snapshot> snapshots,
                                   LocalDate reportDate,
                                   LocalDate targetDate,
                                   LocalDate today,
                                   Double projectionMonthly) {
        NpsReport report = new NpsReport();
        if (account == null) {
            return report;
        }
        report.setConfigured(true);
        report.setPran(account.getPran());
        report.setSubscriberName(account.getMemberName());
        report.setPopName(account.getPopName());
        report.setTierStatus(account.getTierStatus());
        report.setInvestmentOption(account.getInvestmentOption());
        report.setNomineeName(account.getNomineeName());
        report.setNomineePercentage(account.getNomineePercentage());
        report.setMonthlyContribution(round2(account.getMonthlyContribution()));
        report.setContributionStartDate(account.getContributionStartDate());
        report.setXirrPercent(account.getXirrPercent());

        LocalDate asOn = reportDate != null ? reportDate : today;
        report.setReportDate(asOn);

        List<Snapshot> sorted = new ArrayList<>(snapshots == null ? List.of() : snapshots);
        sorted.sort(Comparator.comparing(Snapshot::getDate,
                Comparator.nullsLast(Comparator.naturalOrder())));

        double monthly = account.getMonthlyContribution();
        LocalDate start = account.getContributionStartDate();

        // Time-to-time comparison: every recorded date with its own value.
        for (int i = sorted.size() - 1; i >= 0; i--) {
            Snapshot snapshot = sorted.get(i);
            if (snapshot.getDate() == null) {
                continue;
            }
            NpsReport.HistoryRow row = new NpsReport.HistoryRow();
            row.setValuationDate(snapshot.getDate());
            double value = 0;
            for (Line line : snapshot.getLines()) {
                // Round each scheme first, the way the statement prints it.
                value += round2(line.getUnits() * line.getNav());
            }
            double contribution = snapshot.getTotalContribution() > 0
                    ? snapshot.getTotalContribution()
                    : round2(contributionCount(start, snapshot.getDate()) * monthly);
            row.setTotalContribution(round2(contribution));
            row.setValue(round2(value));
            row.setGain(round2(value - contribution));
            report.getHistory().add(row);
            report.getValuationDates().add(snapshot.getDate());
        }

        // The newest recorded valuation on or before the report date.
        Snapshot base = null;
        for (Snapshot snapshot : sorted) {
            if (snapshot.getDate() != null && !snapshot.getDate().isAfter(asOn)) {
                base = snapshot;
            }
        }

        List<NpsScheme> schemeList = schemes == null ? List.of() : schemes;
        if (base == null) {
            report.setNoValuationYet(true);
            for (NpsScheme scheme : schemeList) {
                NpsReport.SchemeRow row = schemeRow(scheme);
                report.getSchemes().add(row);
            }
            return report;
        }

        report.setValuationDate(base.getDate());
        Map<Long, Line> lineByScheme = new HashMap<>();
        for (Line line : base.getLines()) {
            lineByScheme.put(line.getSchemeId(), line);
        }

        int baseCount = contributionCount(start, base.getDate());
        double baseContribution = base.getTotalContribution() > 0
                ? base.getTotalContribution() : round2(baseCount * monthly);
        int reportCount = contributionCount(start, asOn);
        int laterMonths = Math.max(0, reportCount - baseCount);
        report.setLaterContributions(laterMonths);
        double totalContribution = round2(baseContribution + laterMonths * monthly);

        double totalValue = 0;
        for (NpsScheme scheme : schemeList) {
            NpsReport.SchemeRow row = schemeRow(scheme);
            Line line = lineByScheme.get(scheme.getId());
            double units = line == null ? 0 : line.getUnits();
            double nav = line == null ? 0 : line.getNav();
            double laterUnits = nav > 0
                    ? laterMonths * monthly * scheme.getContributionPercent() / 100.0 / nav
                    : 0;
            double totalUnits = units + laterUnits;
            double value = round2(totalUnits * nav);
            double allocated = round2(totalContribution * scheme.getContributionPercent() / 100.0);

            row.setUnits(totalUnits);
            row.setNav(nav);
            row.setLaterUnits(laterUnits);
            row.setValue(value);
            row.setAllocatedContribution(allocated);
            row.setGain(round2(value - allocated));
            row.setReturnPercent(allocated > 0
                    ? round2((value - allocated) / allocated * 100.0) : 0);
            report.getSchemes().add(row);
            totalValue += value;
        }

        report.setTotalContribution(totalContribution);
        report.setCurrentValue(round2(totalValue));
        report.setGain(round2(totalValue - totalContribution));
        report.setGainPercent(totalContribution > 0
                ? round2((totalValue - totalContribution) / totalContribution * 100.0) : 0);

        if (targetDate != null) {
            if (!targetDate.isAfter(today)) {
                throw new RuntimeException("Projection date must be after today");
            }
            double projectionMonthlyAmount = projectionMonthly != null && projectionMonthly > 0
                    ? projectionMonthly : monthly;
            int months = monthsBetween(today, targetDate);
            double monthlyRate = account.getXirrPercent() <= -100 ? 0
                    : Math.pow(1 + account.getXirrPercent() / 100.0, 1.0 / 12.0) - 1;
            double value = report.getCurrentValue();
            double future = 0;
            for (int i = 0; i < months; i++) {
                value = value * (1 + monthlyRate) + projectionMonthlyAmount;
                future += projectionMonthlyAmount;
            }
            report.setTargetDate(targetDate);
            report.setProjectionMonths(months);
            report.setProjectionMonthlyContribution(round2(projectionMonthlyAmount));
            report.setProjectedValue(round2(value));
            report.setFutureContribution(round2(future));
            report.setTotalContributionAtProjection(round2(totalContribution + future));
        }
        return report;
    }

    private static NpsReport.SchemeRow schemeRow(NpsScheme scheme) {
        NpsReport.SchemeRow row = new NpsReport.SchemeRow();
        row.setSchemeId(scheme.getId());
        row.setSchemeName(scheme.getSchemeName());
        row.setContributionPercent(scheme.getContributionPercent());
        return row;
    }

    /** Full months from the first date to the second date, counting the day of month. */
    public static int monthsBetween(LocalDate from, LocalDate to) {
        if (from == null || to == null || !to.isAfter(from)) {
            return 0;
        }
        int months = (to.getYear() - from.getYear()) * 12 + (to.getMonthValue() - from.getMonthValue());
        if (to.getDayOfMonth() < from.getDayOfMonth()) {
            months--;
        }
        return Math.min(Math.max(0, months), NpsConstants.MAX_MONTHS);
    }

    public static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
