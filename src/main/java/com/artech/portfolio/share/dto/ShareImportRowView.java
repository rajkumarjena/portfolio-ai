package com.artech.portfolio.share.dto;

import lombok.Data;

import java.math.BigDecimal;

/** SHARE_V1 B.d: one row of the Import Entry Grid. */
@Data
public class ShareImportRowView {
    private Long id;
    private String isin;
    private String description;
    private BigDecimal currentBalance;
    private BigDecimal pledgeBalance;
    private BigDecimal closingPrice;
}
