package com.artech.portfolio.share.parser;

import java.time.LocalDate;
import java.util.List;

/**
 * SHARE_V6 4/11: one parsed CDSL report - the holding rows and the last date
 * of the statement period (for example "TO 25-12-2026" or "AS ON 25-12-2026").
 */
public record ParsedReport(List<ParsedHolding> holdings, LocalDate statementDate) {
}
