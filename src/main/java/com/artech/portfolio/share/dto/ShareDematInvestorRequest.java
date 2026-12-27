package com.artech.portfolio.share.dto;

import lombok.Data;

/** SHARE_V3 3/4/7: one investor name sent by Share Holding Configuration. */
@Data
public class ShareDematInvestorRequest {
    private String name;
    private boolean primaryInvestor;
}
