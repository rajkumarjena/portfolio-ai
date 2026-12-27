package com.artech.portfolio.share.dto;

import lombok.Data;

/** SHARE_V3 3/4/7, SHARE_V4 #1: one investor of a demat account. */
@Data
public class ShareDematInvestorRequest {
    /** Existing share_demat_investor id when editing, null for a new investor. */
    private Long id;
    /** Client id of the signed-in client or a mapped family member. */
    private Long clientId;
    private boolean primaryInvestor;
}
