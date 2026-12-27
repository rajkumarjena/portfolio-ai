package com.artech.portfolio.share.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** SHARE_V3 a-c: Investor Mapping panel for one selected My Share Holdings row. */
@Data
public class ShareInvestorMappingView {
    private Long holdingId;
    private String isin;
    private String description;
    private BigDecimal currentBalance;
    private List<ShareDematAccountView> dematAccounts = new ArrayList<>();
    private List<ShareInvestorMappingRowView> rows = new ArrayList<>();
}
