package com.artech.portfolio.smallcase.util;

import java.util.Locale;

/**
 * SC_V3 #8e: one place for the entry grid Type values, their labels and the
 * investor rules. The stored and API values stay the enum names
 * (NEW_INVESTMENT, SIP, REBALANCE, DIVIDEND).
 */
public enum SmallcaseInvestmentType {

    NEW_INVESTMENT("New Investment"),
    SIP("SIP"),
    REBALANCE("Rebalance"),
    DIVIDEND("Dividend");

    private final String label;

    SmallcaseInvestmentType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Returns null when the value is blank or not one of the four types. */
    public static SmallcaseInvestmentType from(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String key = value.trim().toUpperCase(Locale.ROOT);
        for (SmallcaseInvestmentType type : values()) {
            if (type.name().equals(key)) {
                return type;
            }
        }
        return null;
    }

    /** Rebalance and Dividend do not use an investor name. */
    public boolean requiresInvestor() {
        return this != REBALANCE && this != DIVIDEND;
    }

    public boolean isDividend() {
        return this == DIVIDEND;
    }
}
