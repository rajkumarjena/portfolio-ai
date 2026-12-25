package com.artech.portfolio.smallcase.util;

import com.artech.portfolio.smallcase.dto.SmallcaseTransactionRequest;

import java.math.BigDecimal;

/**
 * SC_V2/SC_V3: grid validation rules. Every rule throws IllegalArgumentException
 * with a message the screen shows under the Entry Grid.
 */
public final class SmallcaseRules {

    private SmallcaseRules() {
    }

    public static void validate(SmallcaseTransactionRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Row data is required");
        }
        String rawType = req.getInvestmentType();
        SmallcaseInvestmentType type = SmallcaseInvestmentType.from(rawType);
        if (rawType != null && !rawType.trim().isEmpty() && type == null) {
            throw new IllegalArgumentException(
                    "Type must be New Investment, SIP, Rebalance or Dividend");
        }
        boolean needsName = type == null || type.requiresInvestor();
        if (needsName && req.getInvestorId() == null) {
            throw new IllegalArgumentException("Investor is required");
        }
        // SC_V4 #3: Rebalance amount can be negative (shares sold for less
        // than the investment amount). Every other row keeps a non-negative Amount.
        if (type != SmallcaseInvestmentType.REBALANCE) {
            nonNegative("Amount", req.getMoneyPutIn());
        }
        nonNegative("SMC Chg.", req.getSmcCharge());
        nonNegative("Brokerage", req.getBrokerage());
        nonNegative("Current Investment", req.getCurrentInvestment());
        nonNegative("Divi Amt", req.getDividendAmount());

        if (nonZero(req.getMoneyPutIn()) && req.getInvestmentDate() == null) {
            throw new IllegalArgumentException(
                    "Investment date is required when Amount is more than zero");
        }
    }

    /** Returns the canonical enum name, or null for a blank value. */
    public static String normalizeType(String value) {
        SmallcaseInvestmentType type = SmallcaseInvestmentType.from(value);
        return type == null ? null : type.name();
    }

    private static boolean nonZero(BigDecimal value) {
        return value != null && value.signum() != 0;
    }

    private static void nonNegative(String label, BigDecimal value) {
        if (value != null && value.signum() < 0) {
            throw new IllegalArgumentException(label + " cannot be negative");
        }
    }
}
