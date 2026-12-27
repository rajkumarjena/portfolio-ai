package com.artech.portfolio.share.dto;

import lombok.Data;

import java.math.BigDecimal;

/** SHARE_V3 b: one row of the Investor Mapping panel. */
@Data
public class ShareInvestorMappingRowView {
    private Long dematAccountId;
    private String dematAccountNumber;
    private Long investorId;
    private Long investorClientId;
    private String investorName;
    private BigDecimal shares;
    private String holdingType;
}
