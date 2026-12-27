package com.artech.portfolio.smallcase.dto;

import lombok.Data;

@Data
public class SmallcaseInvestorRequest {
    /** Client id of the signed-in client or a mapped family member. */
    private Long clientId;
}
