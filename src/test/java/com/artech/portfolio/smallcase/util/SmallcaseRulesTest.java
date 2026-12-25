package com.artech.portfolio.smallcase.util;

import com.artech.portfolio.smallcase.dto.SmallcaseTransactionRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** SC_V2: grid validation rules. */
class SmallcaseRulesTest {

    @Test
    void validInvestmentRowPasses() {
        SmallcaseTransactionRequest request = base();
        request.setInvestmentDate(LocalDate.of(2024, 5, 31));
        request.setMoneyPutIn(new BigDecimal("7600"));
        request.setInvestmentType("NEW_INVESTMENT");
        assertDoesNotThrow(() -> SmallcaseRules.validate(request));
    }

    @Test
    void zeroAmountRowNeedsNoInvestmentDate() {
        SmallcaseTransactionRequest request = base();
        request.setMoneyPutIn(BigDecimal.ZERO);
        request.setInvestmentType("SIP");
        assertDoesNotThrow(() -> SmallcaseRules.validate(request));
    }

    @Test
    void investorIsRequiredForInvestmentRows() {
        SmallcaseTransactionRequest request = base();
        request.setInvestorId(null);
        assertMessage(request, "Investor is required");
    }

    @Test
    void rebalanceAndDividendDoNotNeedInvestor() {
        SmallcaseTransactionRequest rebalance = base();
        rebalance.setInvestorId(null);
        rebalance.setInvestmentType("REBALANCE");
        rebalance.setMoneyPutIn(new BigDecimal("1000"));
        rebalance.setInvestmentDate(LocalDate.of(2026, 1, 1));
        assertDoesNotThrow(() -> SmallcaseRules.validate(rebalance));

        SmallcaseTransactionRequest dividend = base();
        dividend.setInvestorId(null);
        dividend.setInvestmentType("DIVIDEND");
        dividend.setMoneyPutIn(new BigDecimal("500"));
        dividend.setInvestmentDate(LocalDate.of(2026, 1, 1));
        assertDoesNotThrow(() -> SmallcaseRules.validate(dividend));
    }

    @Test
    void moneyValuesCannotBeNegative() {
        SmallcaseTransactionRequest request = base();
        request.setMoneyPutIn(new BigDecimal("-1"));
        assertMessage(request, "cannot be negative");

        SmallcaseTransactionRequest sip = base();
        sip.setInvestmentType("SIP");
        sip.setMoneyPutIn(new BigDecimal("-1"));
        assertMessage(sip, "cannot be negative");
    }

    @Test
    void rebalanceAmountCanBeNegative() {
        SmallcaseTransactionRequest request = base();
        request.setInvestorId(null);
        request.setInvestmentType("REBALANCE");
        request.setMoneyPutIn(new BigDecimal("-1000"));
        request.setInvestmentDate(LocalDate.of(2026, 1, 1));
        assertDoesNotThrow(() -> SmallcaseRules.validate(request));
    }

    @Test
    void negativeRebalanceStillNeedsInvestmentDate() {
        SmallcaseTransactionRequest request = base();
        request.setInvestorId(null);
        request.setInvestmentType("REBALANCE");
        request.setMoneyPutIn(new BigDecimal("-1000"));
        assertMessage(request, "Investment date is required");
    }

    @Test
    void positiveAmountNeedsInvestmentDate() {
        SmallcaseTransactionRequest request = base();
        request.setMoneyPutIn(new BigDecimal("100"));
        request.setInvestmentDate(null);
        assertMessage(request, "Investment date is required");
    }

    @Test
    void typeMustBeOneOfTheFourChoices() {
        SmallcaseTransactionRequest request = base();
        request.setInvestmentType("DIVIDEND");
        assertDoesNotThrow(() -> SmallcaseRules.validate(request));

        request.setInvestmentType("LUMP_SUM");
        assertMessage(request, "Type must be");
    }

    private static SmallcaseTransactionRequest base() {
        SmallcaseTransactionRequest request = new SmallcaseTransactionRequest();
        request.setInvestorId(1L);
        return request;
    }

    private static void assertMessage(SmallcaseTransactionRequest request, String text) {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> SmallcaseRules.validate(request));
        assertTrue(ex.getMessage().contains(text),
                "Expected message to contain '" + text + "' but was: " + ex.getMessage());
    }
}
