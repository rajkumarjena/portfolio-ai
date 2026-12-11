package com.artech.portfolio.monthlyplanner.dto;

import lombok.Data;

/**
 * MP_V7 #3 - one match of the "Fund Transfer to" drop-down: every registered
 * client whose name or PAN contains the typed text, with the family flag the
 * note wording depends on.
 */
@Data
public class FundTransferClientView {
    private Long id;
    private String name;
    private boolean family;
}
