package com.artech.portfolio.share.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * SHARE_V1 B.e: the three editable fields of an Import Entry Grid row.
 * SHARE_V2 D: Accept All sends the row id with its values.
 */
@Data
public class ShareImportRowRequest {
    private Long id;
    private BigDecimal currentBalance;
    private BigDecimal pledgeBalance;
    private BigDecimal closingPrice;
}
