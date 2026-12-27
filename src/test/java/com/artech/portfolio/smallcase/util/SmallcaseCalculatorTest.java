package com.artech.portfolio.smallcase.util;

import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.smallcase.dto.SmallcaseInvestorSummaryView;
import com.artech.portfolio.smallcase.dto.SmallcaseReportView;
import com.artech.portfolio.smallcase.dto.SmallcaseRowView;
import com.artech.portfolio.smallcase.entity.SmallcaseInvestor;
import com.artech.portfolio.smallcase.entity.SmallcaseTransaction;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** SC_V2: header arithmetic, current investment allocation and summary. */
class SmallcaseCalculatorTest {

    private static final LocalDate AS_OF = LocalDate.of(2026, 10, 20);

    @Test
    void rebalanceIsDistributedToNamedInvestmentsAndHeaderFollowsSpec() {
        SmallcaseInvestor anju = investor(10L, "Anju");
        SmallcaseInvestor raj = investor(11L, "Raj");

        List<SmallcaseTransaction> rows = List.of(
                investment(raj, "NEW_INVESTMENT", "100", "10", "5"),
                investment(raj, "SIP", "300", "0", "0"),
                investment(anju, "NEW_INVESTMENT", "200", "0", "0"),
                investment(anju, "SIP", "400", "0", "0"),
                dividendOrRebalance(null, "REBALANCE", "1000"),
                dividendOrRebalance(null, "DIVIDEND", "500"));

        SmallcaseReportView report = SmallcaseCalculator.build(1L, "Flagship",
                List.of(anju, raj), rows,
                new BigDecimal("87045"), new BigDecimal("94323"), AS_OF);

        assertEquals(new BigDecimal("200.00"), report.getRows().get(0).getCurrentInvestment());
        assertEquals(new BigDecimal("600.00"), report.getRows().get(1).getCurrentInvestment());
        assertEquals(new BigDecimal("400.00"), report.getRows().get(2).getCurrentInvestment());
        assertEquals(new BigDecimal("800.00"), report.getRows().get(3).getCurrentInvestment());
        assertEquals(new BigDecimal("0.00"), report.getRows().get(4).getCurrentInvestment());
        assertEquals(new BigDecimal("0.00"), report.getRows().get(5).getCurrentInvestment());

        assertEquals(new BigDecimal("87045.00"), report.getHeader().getRealizedReturns());
        assertEquals(new BigDecimal("94323.00"), report.getHeader().getCurrentReturns());
        assertEquals(new BigDecimal("500.00"), report.getHeader().getTotalDividend());
        assertEquals(new BigDecimal("181868.00"), report.getHeader().getTotalReturns());
        assertEquals(new BigDecimal("2000.00"), report.getHeader().getCurrentInvestment());
        assertEquals(new BigDecimal("96323.00"), report.getHeader().getCurrentValue());

        SmallcaseInvestorSummaryView rajSummary = report.getInvestorSummary().get(1);
        assertEquals(new BigDecimal("800.00"), rajSummary.getCurrentInvestment());
        assertEquals(new BigDecimal("38529.20"), rajSummary.getCurrentValue());
        SmallcaseInvestorSummaryView anjuSummary = report.getInvestorSummary().get(0);
        assertEquals(new BigDecimal("1200.00"), anjuSummary.getCurrentInvestment());
        assertEquals(new BigDecimal("57793.80"), anjuSummary.getCurrentValue());
        assertEquals(new BigDecimal("96323.00"), report.getGrandTotal().getCurrentValue());
    }

    @Test
    void investorWithNoInvestmentIsNotInTheSummary() {
        SmallcaseInvestor anju = investor(10L, "Anju");
        SmallcaseInvestor raj = investor(11L, "Raj");
        List<SmallcaseTransaction> rows = List.of(
                investment(raj, "NEW_INVESTMENT", "100", "0", "0"));

        SmallcaseReportView report = SmallcaseCalculator.build(1L, "Flagship",
                List.of(anju, raj), rows, null, null, AS_OF);

        assertEquals(1, report.getInvestorSummary().size());
        assertEquals("Raj", report.getInvestorSummary().get(0).getInvestorName());
        assertEquals(2, report.getInvestors().size());
    }

    @Test
    void totalsBandSumsGridColumns() {
        SmallcaseInvestor raj = investor(11L, "Raj");
        List<SmallcaseTransaction> rows = List.of(
                investment(raj, "NEW_INVESTMENT", "100", "10", "5"));

        SmallcaseReportView report = SmallcaseCalculator.build(1L, "Flagship",
                List.of(raj), rows, null, null, AS_OF);

        assertEquals(new BigDecimal("100.00"), report.getTotals().getMoneyPutIn());
        assertEquals(new BigDecimal("10.00"), report.getTotals().getSmcCharge());
        assertEquals(new BigDecimal("5.00"), report.getTotals().getBrokerage());
        assertEquals(new BigDecimal("115.00"), report.getTotals().getActualCost());
        assertEquals(new BigDecimal("100.00"), report.getTotals().getCurrentInvestment());
        assertEquals(new BigDecimal("0.00"), report.getTotals().getTotalDividend());
        assertEquals(new BigDecimal("100.00"), report.getHeader().getCurrentValue());
    }

    @Test
    void blankOptionalCellsStayNullAndZeroInvestmentRowIsAllowed() {
        SmallcaseInvestor raj = investor(11L, "Raj");
        SmallcaseTransaction row = new SmallcaseTransaction();
        row.setInvestor(raj);
        row.setInvestmentType("SIP");

        SmallcaseReportView report = SmallcaseCalculator.build(1L, "Flagship",
                List.of(raj), List.of(row), null, null, AS_OF);

        SmallcaseRowView view = report.getRows().get(0);
        assertNull(view.getMoneyPutIn());
        assertNull(view.getSmcCharge());
        assertNull(view.getDividendDate());
        assertNull(view.getDividendAmount());
        assertEquals(new BigDecimal("0.00"), view.getActualCost());
        assertEquals(new BigDecimal("0.00"), report.getHeader().getCurrentReturns());
    }

    @Test
    void currencyIsRoundedToTwoDecimals() {
        SmallcaseInvestor raj = investor(11L, "Raj");
        SmallcaseTransaction row = investment(raj, "NEW_INVESTMENT", "100.105", "0.005", "0");
        row.setInvestmentDate(AS_OF);

        SmallcaseReportView report = SmallcaseCalculator.build(1L, "Flagship",
                List.of(raj), List.of(row), null, new BigDecimal("100.11"), AS_OF);

        assertEquals(new BigDecimal("100.11"), report.getTotals().getMoneyPutIn());
        assertEquals(new BigDecimal("100.12"), report.getTotals().getActualCost());
        assertEquals(new BigDecimal("100.11"), report.getTotals().getCurrentInvestment());
        assertEquals(new BigDecimal("200.22"), report.getHeader().getCurrentValue());
    }

    private static SmallcaseInvestor investor(Long id, String name) {
        Client client = new Client();
        client.setId(id);
        client.setName(name);
        SmallcaseInvestor investor = new SmallcaseInvestor();
        investor.setId(id);
        investor.setClient(client);
        return investor;
    }

    private static SmallcaseTransaction investment(SmallcaseInvestor investor, String type,
                                                   String amount, String smc, String brokerage) {
        SmallcaseTransaction tx = new SmallcaseTransaction();
        tx.setInvestor(investor);
        tx.setInvestmentType(type);
        tx.setInvestmentDate(LocalDate.of(2024, 5, 31));
        tx.setMoneyPutIn(dec(amount));
        tx.setSmcCharge(dec(smc));
        tx.setBrokerage(dec(brokerage));
        return tx;
    }

    private static SmallcaseTransaction dividendOrRebalance(SmallcaseInvestor investor,
                                                            String type, String amount) {
        SmallcaseTransaction tx = new SmallcaseTransaction();
        tx.setInvestor(investor);
        tx.setInvestmentType(type);
        tx.setInvestmentDate(LocalDate.of(2024, 7, 3));
        tx.setMoneyPutIn(dec(amount));
        return tx;
    }

    private static BigDecimal dec(String value) {
        return value == null ? null : new BigDecimal(value);
    }
}
