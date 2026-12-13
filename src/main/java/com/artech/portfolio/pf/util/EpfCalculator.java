package com.artech.portfolio.pf.util;

import com.artech.portfolio.pf.dto.EpfReport;
import com.artech.portfolio.pf.entity.EpfAccount;
import com.artech.portfolio.pf.entity.EpfContribution;
import com.artech.portfolio.pf.entity.EpfRate;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * FIX_INCOME_V2: the EPF passbook report. Balances are kept in the two passbook
 * columns - employee (share plus VPF) and employer.
 *
 * <p>Interest follows the EPFO monthly running balance method: each month of a
 * financial year earns that month's opening balance times the declared rate
 * divided by 12, and the sum is credited on 31 March, rounded down to the
 * rupee. A contribution paid in a month is added at that month's end, so it
 * earns interest from the next month on.</p>
 */
public final class EpfCalculator {

    /** Guard so a bad date can never create thousands of rows. */
    private static final int MAX_MONTHS = 1200;

    /** EPFO spreads the yearly rate over twelve months. */
    private static final double MONTHS_IN_YEAR = 12.0;

    private static final DateTimeFormatter WAGE_MONTH =
            DateTimeFormatter.ofPattern("MMM-yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DISPLAY_DATE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH);

    private EpfCalculator() {
    }

    /**
     * The months after the last logged contribution, up to today, on the same
     * day of the month. These are the rows the sync button adds.
     */
    public static List<LocalDate> monthlyDatesAfter(LocalDate lastDate, LocalDate today) {
        List<LocalDate> dates = new ArrayList<>();
        if (lastDate == null || today == null || !lastDate.isBefore(today)) {
            return dates;
        }
        int day = lastDate.getDayOfMonth();
        int months = 0;
        LocalDate next = inMonth(lastDate.plusMonths(1), day);
        while (!next.isAfter(today) && months < MAX_MONTHS) {
            dates.add(next);
            months++;
            next = inMonth(next.plusMonths(1), day);
        }
        return dates;
    }

    /** The rate that applies to a financial year: the newest one declared on or before its first day. */
    public static double interestRateFor(LocalDate financialYearStart, List<EpfRate> rates) {
        double rate = PfConstants.EPF_DEFAULT_INTEREST_RATE;
        if (rates == null) {
            return rate;
        }
        for (EpfRate row : rates) {
            if (row.getEffectiveDate() != null && !row.getEffectiveDate().isAfter(financialYearStart)) {
                rate = row.getInterestRate();
                break;
            }
        }
        return rate;
    }

    /**
     * Build the passbook for the selected financial year.
     *
     * <p>The years between the carry-forward day and the selected year are
     * walked in order, so the opening balances, the yearly interest and the
     * closing balances always add up. A year that is not over yet shows
     * forecast interest at the latest declared rate.</p>
     */
    public static EpfReport report(EpfAccount account,
                                   List<EpfContribution> rows,
                                   List<EpfRate> rates,
                                   String requestedYear,
                                   LocalDate today) {
        EpfReport report = new EpfReport();
        if (account == null) {
            return report;
        }
        report.setConfigured(true);
        report.setUan(account.getUan());
        report.setEmployerName(account.getEmployerName());
        report.setMemberName(account.getMemberName());

        LocalDate openingDate = account.getOpeningDate() != null ? account.getOpeningDate() : today;
        // The carry-forward day closes the previous year, so the passbook starts the day after.
        LocalDate firstYearStart = PfFinancialYear.start(openingDate.plusDays(1));
        LocalDate lastYearStart = PfFinancialYear.start(today);

        for (LocalDate start = lastYearStart; !start.isBefore(firstYearStart); start = start.minusYears(1)) {
            report.getFinancialYears().add(PfFinancialYear.longLabel(start));
        }

        LocalDate selectedStart = PfFinancialYear.parseLongLabel(requestedYear);
        if (selectedStart == null || selectedStart.isBefore(firstYearStart)
                || selectedStart.isAfter(lastYearStart)) {
            selectedStart = lastYearStart;
        }
        report.setFinancialYear(PfFinancialYear.longLabel(selectedStart));

        List<EpfContribution> sorted = new ArrayList<>(rows == null ? List.of() : rows);
        sorted.sort(Comparator.comparing(EpfContribution::getContributionDate,
                Comparator.nullsFirst(Comparator.naturalOrder())));

        double employee = account.getOpeningEmployeeBalance();
        double employer = account.getOpeningEmployerBalance();
        double cumulativeInterest = 0;

        LocalDate yearStart = firstYearStart;
        while (!yearStart.isAfter(selectedStart)) {
            LocalDate yearEnd = PfFinancialYear.end(yearStart);
            boolean selected = yearStart.equals(selectedStart);

            double openingEmployee = employee;
            double openingEmployer = employer;
            double contributionEmployee = 0;
            double contributionEmployer = 0;
            double transferEmployee = 0;
            double transferEmployer = 0;
            double withdrawalEmployee = 0;
            double withdrawalEmployer = 0;
            List<EpfReport.Row> transactions = new ArrayList<>();

            double rate = interestRateFor(yearStart, rates);
            double monthRate = rate / 100.0 / MONTHS_IN_YEAR;
            double monthlyEmployee = 0;
            double monthlyEmployer = 0;

            List<EpfContribution> yearRows = new ArrayList<>();
            for (EpfContribution row : sorted) {
                LocalDate date = row.getContributionDate();
                if (date != null && !date.isBefore(yearStart) && !date.isAfter(yearEnd)) {
                    yearRows.add(row);
                }
            }

            // EPFO maths: interest each month on that month's opening balance.
            // The transactions of a month are added at its end, before the next month.
            int nextRow = 0;
            for (int month = 0; month < (int) MONTHS_IN_YEAR; month++) {
                LocalDate monthStart = yearStart.plusMonths(month);
                LocalDate monthEnd = monthStart.withDayOfMonth(monthStart.lengthOfMonth());

                monthlyEmployee = round2(monthlyEmployee + employee * monthRate);
                monthlyEmployer = round2(monthlyEmployer + employer * monthRate);

                for (; nextRow < yearRows.size(); nextRow++) {
                    EpfContribution row = yearRows.get(nextRow);
                    if (row.getContributionDate().isAfter(monthEnd)) {
                        break;
                    }
                    double rowEmployee = row.getEmployeeShare() + row.getVpf();
                    double rowEmployer = row.getEmployerShare();
                    String type = transactionType(row);

                    if (PfConstants.EPF_WITHDRAWAL.equals(type)) {
                        withdrawalEmployee = round2(withdrawalEmployee + rowEmployee);
                        withdrawalEmployer = round2(withdrawalEmployer + rowEmployer);
                        employee = round2(employee - rowEmployee);
                        employer = round2(employer - rowEmployer);
                    } else {
                        if (PfConstants.EPF_TRANSFER_IN.equals(type)) {
                            transferEmployee = round2(transferEmployee + rowEmployee);
                            transferEmployer = round2(transferEmployer + rowEmployer);
                        } else {
                            contributionEmployee = round2(contributionEmployee + rowEmployee);
                            contributionEmployer = round2(contributionEmployer + rowEmployer);
                        }
                        employee = round2(employee + rowEmployee);
                        employer = round2(employer + rowEmployer);
                    }

                    if (selected) {
                        transactions.add(0, passbookRow(row, type));
                    }
                }
            }

            // The passbook credits the yearly interest in whole rupees.
            double interestEmployee = Math.floor(monthlyEmployee);
            double interestEmployer = Math.floor(monthlyEmployer);
            employee = round2(employee + interestEmployee);
            employer = round2(employer + interestEmployer);
            cumulativeInterest = round2(cumulativeInterest + interestEmployee + interestEmployer);

            if (selected) {
                report.setOpeningAsOn(DISPLAY_DATE.format(yearStart.minusDays(1)));
                report.setOpeningEmployee(round2(openingEmployee));
                report.setOpeningEmployer(round2(openingEmployer));
                report.setTransactions(transactions);
                report.setContributionEmployee(contributionEmployee);
                report.setContributionEmployer(contributionEmployer);
                report.setTransferEmployee(transferEmployee);
                report.setTransferEmployer(transferEmployer);
                report.setWithdrawalEmployee(withdrawalEmployee);
                report.setWithdrawalEmployer(withdrawalEmployer);
                report.setInterestAsOn(DISPLAY_DATE.format(yearEnd));
                report.setInterestForecast(yearEnd.isAfter(today));
                report.setInterestRate(rate);
                report.setInterestEmployee(interestEmployee);
                report.setInterestEmployer(interestEmployer);
                report.setClosingEmployee(employee);
                report.setClosingEmployer(employer);
                report.setTotalClosing(round2(employee + employer));
                report.setTotalInterest(cumulativeInterest);
            }

            yearStart = yearStart.plusYears(1);
        }
        return report;
    }

    /** Passbook transaction type of a row, defaulting to a monthly contribution. */
    public static String transactionType(EpfContribution row) {
        String type = row.getTransactionType();
        if (PfConstants.EPF_TRANSFER_IN.equals(type) || PfConstants.EPF_WITHDRAWAL.equals(type)) {
            return type;
        }
        return PfConstants.EPF_CONTRIBUTION;
    }

    /** "Mar-2026": the wage month a contribution paid in the next month belongs to. */
    public static String wageMonth(LocalDate contributionDate) {
        return contributionDate == null ? "" : WAGE_MONTH.format(contributionDate.minusMonths(1));
    }

    private static EpfReport.Row passbookRow(EpfContribution row, String type) {
        EpfReport.Row line = new EpfReport.Row();
        line.setTransactionDate(row.getContributionDate());
        line.setType(type);
        line.setEmployee(round2(row.getEmployeeShare() + row.getVpf()));
        line.setEmployer(round2(row.getEmployerShare()));
        if (PfConstants.EPF_TRANSFER_IN.equals(type)) {
            line.setWageMonth("");
            line.setParticulars("Transfer-In / VDR");
        } else if (PfConstants.EPF_WITHDRAWAL.equals(type)) {
            line.setWageMonth("");
            line.setParticulars("Withdrawal");
        } else {
            LocalDate wageMonth = row.getContributionDate().minusMonths(1);
            line.setWageMonth(WAGE_MONTH.format(wageMonth));
            line.setParticulars("Cont. for the Due-Month "
                    + String.format("%04d%02d", wageMonth.getYear(), wageMonth.getMonthValue()));
        }
        return line;
    }

    private static LocalDate inMonth(LocalDate date, int day) {
        return date.withDayOfMonth(Math.min(day, date.lengthOfMonth()));
    }

    public static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
