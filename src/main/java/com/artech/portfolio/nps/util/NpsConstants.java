package com.artech.portfolio.nps.util;

/**
 * APY-NPS.md 3, 8: constants of the National Pension System Tier I screen,
 * taken from the sample NPS statement (nps.pdf).
 */
public final class NpsConstants {

    /** POP Name printed on the statement. */
    public static final String DEFAULT_POP_NAME = "HDFC PENSION MANAGEMENT COMPANY LIMITED";
    /** POP Registration No printed on the statement. */
    public static final String DEFAULT_POP_REG_NO = "1615939";
    /** Tier I Status printed on the statement. */
    public static final String DEFAULT_TIER_STATUS = "Active";
    /** Investment Option printed on the statement. */
    public static final String DEFAULT_INVESTMENT_OPTION = "Active Choice";
    /** Scheme names printed on the statement. */
    public static final String SCHEME_E = "NPS TRUST- A/C HDFC PENSION FUND MANAGEMENT LIMITED SCHEME E - TIER I POP";
    public static final String SCHEME_C = "NPS TRUST- A/C HDFC PENSION FUND MANAGEMENT LIMITED SCHEME C - TIER I POP";
    public static final String SCHEME_G = "NPS TRUST- A/C HDFC PENSION FUND MANAGEMENT LIMITED SCHEME G - TIER I POP";

    /** Guard so a bad projection date can never loop for too long. */
    public static final int MAX_MONTHS = 1200;

    private NpsConstants() {
    }
}
