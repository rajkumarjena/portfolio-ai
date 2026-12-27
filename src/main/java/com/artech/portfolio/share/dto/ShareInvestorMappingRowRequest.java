package com.artech.portfolio.share.dto;

import lombok.Data;

import java.math.BigDecimal;

/** SHARE_V3 b/e/f: one Investor Mapping row sent by the panel Save button. */
@Data
public class ShareInvestorMappingRowRequest {
    private Long dematAccountId;
    private Long investorId;
    private BigDecimal shares;
    private String holdingType;
}
