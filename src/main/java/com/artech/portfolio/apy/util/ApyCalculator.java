package com.artech.portfolio.apy.util;

import com.artech.portfolio.apy.dto.ApyReport;
import com.artech.portfolio.apy.entity.ApyAccount;
import com.artech.portfolio.pf.util.PfFinancialYear;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * APY-NPS.md 1, 2: the APY contribution schedule and valuation.
 *
 * <p>The contribution dates start on the fed start date and repeat every month,
 * six months or year. Each contribution earns the fed interest % from its own
 * date to the day it is valued, compounded yearly (actual days / 365), so the
 * total amount as of today follows from the contribution amount and the dates.
 * The same valuation is used for any earlier day, which gives the yearly and
 * date-range growth in the report.</p>
 */
public final class ApyCalculator {

    /** Guard so a bad start date can never create thousands of rows. */
    private static final int MAX_CONTRIBUTIONS = 5000;

    private ApyCalculator() {
    }

    /** The contribution dates from start up to and including until. */
    public static List<LocalDate> contributionDates(LocalDate start,
                                                    String periodicity,
                                                    LocalDate until) {
        List<LocalDate> dates = new ArrayList<>();
        if (start == null || until == null || start.isAfter(until)) {
            return dates;
        }
        String period = ApyConstants.normalizePeriodicity(periodicity);
        for (int k = 0; k < MAX_CONTRIBUTIONS; k++) {
            LocalDate date = nth(start, period, k);
            if (date.isAfter(until)) {
                break;
            }
            dates.add(date);
        }
        return dates;
    }

    private static LocalDate nth(LocalDate start, String periodicity, int k) {
        if (ApyConstants.MONTHLY.equals(periodicity)) {
            return start.plusMonths(k);
        }
        if (ApyConstants.YEARLY.equals(periodicity)) {
            return start.plusYears(k);
        }
        return start.plusMonths(6L * k);
    }

    /**
     * Value as of the given day: every contribution on or before that day grows
     * at the yearly rate from its own date. Compounded yearly.
     */
    public static double valueAt(List<LocalDate> contributionDates,
                                 double contributionAmount,
                                 double interestRatePercent,
                                 LocalDate asOf) {
        if (contributionDates == null || asOf == null || contributionAmount <= 0) {
            return 0;
        }
        double yearly = 1 + interestRatePercent / 100.0;
        double total = 0;
        for (LocalDate date : contributionDates) {
            if (date.isAfter(asOf)) {
                break;
            }
            long days = ChronoUnit.DAYS.between(date, asOf);
            total += contributionAmount * Math.pow(yearly, days / 365.0);
        }
        return round2(total);
    }

    /** Build the report as of today, with the selected year and optional date range. */
    public static ApyReport report(ApyAccount account,
                                   String requestedYear,
                                   LocalDate from,
                                   LocalDate to,
                                   LocalDate today) {
        ApyReport report = new ApyReport();
        if (account == null) {
            return report;
        }
        report.setConfigured(true);
        report.setPran(account.getPran());
        report.setSubscriberName(account.getMemberName());
        report.setRegistrationDate(account.getRegistrationDate());
        report.setIraStatus(account.getIraStatus());
        report.setNomineeName(account.getNomineeName());
        report.setBankName(account.getBankName());
        report.setSavingBankAccountNumber(account.getSavingBankAccountNumber());
        report.setApyBankName(account.getApyBankName());
        report.setApyBankBranch(account.getApyBankBranch());
        report.setApySpRegNo(account.getApySpRegNo());
        report.setPensionAmount(account.getPensionAmount());
        report.setContributionAmount(round2(account.getContributionAmount()));
        report.setPeriodicity(ApyConstants.normalizePeriodicity(account.getPeriodicity()));
        report.setInterestRate(account.getInterestRate());

        LocalDate start = account.getContributionStartDate() != null
                ? account.getContributionStartDate() : today;
        report.setContributionStartDate(start);
        report.setAsOn(today);

        String periodicity = ApyConstants.normalizePeriodicity(account.getPeriodicity());
        double amount = account.getContributionAmount();
        double rate = account.getInterestRate();

        List<LocalDate> dates = contributionDates(start, periodicity, today);
        report.setTotalContributions(dates.size());
        report.setTotalContribution(round2(amount * dates.size()));
        report.setCurrentValue(valueAt(dates, amount, rate, today));
        report.setGain(round2(report.getCurrentValue() - report.getTotalContribution()));
        for (LocalDate date : dates) {
            ApyReport.ScheduleRow row = new ApyReport.ScheduleRow();
            row.setDueDate(date);
            row.setAmount(round2(amount));
            report.getSchedule().add(row);
        }

        LocalDate firstYearStart = PfFinancialYear.start(start);
        LocalDate lastYearStart = PfFinancialYear.start(today);
        for (LocalDate year = lastYearStart; !year.isBefore(firstYearStart); year = year.minusYears(1)) {
            report.getFinancialYears().add(PfFinancialYear.longLabel(year));
        }

        LocalDate selectedStart = PfFinancialYear.parseLongLabel(requestedYear);
        if (selectedStart == null || selectedStart.isBefore(firstYearStart)
                || selectedStart.isAfter(lastYearStart)) {
            selectedStart = lastYearStart;
        }
        report.setFinancialYear(PfFinancialYear.longLabel(selectedStart));

        double periodOpening = 0;
        double periodContributions = 0;
        double periodGrowth = 0;
        double periodClosing = 0;
        boolean first = true;
        for (LocalDate yearStart = firstYearStart; !yearStart.isAfter(selectedStart);
             yearStart = yearStart.plusYears(1)) {
            LocalDate yearEnd = PfFinancialYear.end(yearStart);
            LocalDate effectiveEnd = yearEnd.isAfter(today) ? today : yearEnd;

            double opening = valueAt(dates, amount, rate, yearStart.minusDays(1));
            int count = 0;
            for (LocalDate date : dates) {
                if (!date.isBefore(yearStart) && !date.isAfter(yearEnd)) {
                    count++;
                }
            }
            double contributions = round2(count * amount);
            double closing = valueAt(dates, amount, rate, effectiveEnd);
            double growth = round2(closing - opening - contributions);

            ApyReport.Row row = new ApyReport.Row();
            row.setFinancialYear(PfFinancialYear.longLabel(yearStart));
            row.setOpeningValue(opening);
            row.setContributions(contributions);
            row.setGrowth(growth);
            row.setClosingValue(closing);
            row.setInProgress(yearEnd.isAfter(today));
            report.getYears().add(row);

            if (first) {
                periodOpening = opening;
                first = false;
            }
            periodContributions = round2(periodContributions + contributions);
            periodGrowth = round2(periodGrowth + growth);
            periodClosing = closing;
        }
        report.setPeriodOpeningValue(periodOpening);
        report.setPeriodContribution(periodContributions);
        report.setPeriodGrowth(periodGrowth);
        report.setPeriodClosingValue(periodClosing);

        if (from != null && to != null) {
            if (from.isAfter(to)) {
                throw new RuntimeException("\"From\" date cannot be after \"To\" date");
            }
            LocalDate rangeFrom = from;
            LocalDate rangeTo = to.isAfter(today) ? today : to;
            report.setRangeFrom(rangeFrom);
            report.setRangeTo(rangeTo);
            if (!rangeFrom.isAfter(rangeTo)) {
                double opening = valueAt(dates, amount, rate, rangeFrom.minusDays(1));
                double closing = valueAt(dates, amount, rate, rangeTo);
                int count = 0;
                for (LocalDate date : dates) {
                    if (!date.isBefore(rangeFrom) && !date.isAfter(rangeTo)) {
                        count++;
                    }
                }
                double contributions = round2(count * amount);
                report.setRangeContributions(count);
                report.setRangeOpeningValue(opening);
                report.setRangeContribution(contributions);
                report.setRangeGrowth(round2(closing - opening - contributions));
                report.setRangeClosingValue(closing);
            }
        }
        return report;
    }

    public static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
