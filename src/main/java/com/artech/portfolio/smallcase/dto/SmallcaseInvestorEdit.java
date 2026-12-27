package com.artech.portfolio.smallcase.dto;

import lombok.Data;

/** SC_V4 #1 / SHARE_V4 #3: one investor row sent by the Smallcase Setup form. */
@Data
public class SmallcaseInvestorEdit {
    /** Existing smallcase_investor id, or null for a newly added investor. */
    private Long id;
    /** Client id of the signed-in client or a mapped family member. */
    private Long clientId;
}
