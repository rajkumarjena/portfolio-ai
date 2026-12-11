package com.artech.portfolio.monthlyplanner.dto;

import lombok.Data;

/** MP_V7 - the Fund Transfer pop-up's submit payload. */
@Data
public class FundTransferRequest {
    private Long payeeClientId;
    private Double amount;
    /** "yyyy-MM-dd" - the date the transfer is made. */
    private String transferDate;
    private boolean recurring;
    private String frequency;
    private String note;
}
