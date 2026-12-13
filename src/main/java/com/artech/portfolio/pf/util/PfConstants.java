package com.artech.portfolio.pf.util;

/**
 * FIX_INCOME_V1: constants shared by the EPF and PPF screens.
 */
public final class PfConstants {

    public static final String EPF = "EPF";
    public static final String PPF = "PPF";

    /** Rate the government declared for EPF, used until a rate is fed. */
    public static final double EPF_DEFAULT_INTEREST_RATE = 8.25;

    /** Passbook transaction kinds (FIX_INCOME_V2 #8, #9). */
    public static final String EPF_CONTRIBUTION = "CONTRIBUTION";
    public static final String EPF_TRANSFER_IN = "TRANSFER_IN";
    public static final String EPF_WITHDRAWAL = "WITHDRAWAL";

    /** PPF account status (FIX_INCOME_V3 #2). */
    public static final String PPF_STATUS_OPEN = "OPEN";
    public static final String PPF_STATUS_CLOSED = "CLOSED";

    /** PPF allows at most 1.5 lakh of deposits in one financial year. */
    public static final double PPF_YEARLY_LIMIT = 150000.0;
    public static final int PPF_LOCK_IN_YEARS = 15;
    /** A PPF account extends in blocks of five years after maturity. */
    public static final int PPF_EXTENSION_YEARS = 5;
    public static final double PPF_DEFAULT_INTEREST_RATE = 7.1;

    public static final String DEPOSIT_LUMP_SUM = "LUMP_SUM";
    public static final String DEPOSIT_MONTHLY = "MONTHLY";

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_EXTENDED = "EXTENDED";

    private PfConstants() {
    }
}
