package com.artech.portfolio.apy.util;

/**
 * APY-NPS.md 1: constants of the Atal Pension Yojana screen. The contribution
 * periodicity matches the statement: monthly, half yearly or yearly.
 */
public final class ApyConstants {

    public static final String MONTHLY = "MONTHLY";
    public static final String HALF_YEARLY = "HALF_YEARLY";
    public static final String YEARLY = "YEARLY";

    /** IRA status printed on the APY statement header. */
    public static final String DEFAULT_IRA_STATUS = "IRA compliant";
    /** APY-SP bank name printed on the statement. */
    public static final String DEFAULT_BANK_NAME = "IDBI BANK LTD";

    /** Used until the client feeds the interest rate of the return. */
    public static final double DEFAULT_INTEREST_RATE = 8.0;

    private ApyConstants() {
    }

    /** Returns one of the three accepted periodicities, defaulting to half yearly. */
    public static String normalizePeriodicity(String periodicity) {
        if (MONTHLY.equals(periodicity) || YEARLY.equals(periodicity)) {
            return periodicity;
        }
        return HALF_YEARLY;
    }

    /** Human label of the periodicity, as the statement prints it. */
    public static String periodicityLabel(String periodicity) {
        if (MONTHLY.equals(periodicity)) {
            return "Monthly";
        }
        if (YEARLY.equals(periodicity)) {
            return "Yearly";
        }
        return "Half Yearly";
    }
}
