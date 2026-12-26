package com.artech.portfolio.share.parser;

import java.math.BigDecimal;

/**
 * SHARE_V1 B: one holding row read from the "STATEMENT OF HOLDINGS" table of
 * a CDSL Transaction Cum Holding Statement PDF.
 */
public record ParsedHolding(String isin, String description,
                            BigDecimal currentBalance, BigDecimal pledgeBalance,
                            BigDecimal closingPrice) {
}
