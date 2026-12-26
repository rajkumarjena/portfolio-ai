package com.artech.portfolio.share.dto;

import lombok.Data;

import java.math.BigDecimal;

/** SHARE_V1 A.3: the four editable fields of an existing Holding Entry Grid row. */
@Data
public class ShareHoldingUpdateRequest {
    private BigDecimal currentBalance;
    private BigDecimal pledgeBalance;
    private BigDecimal avgBuyPrice;
    private BigDecimal closingPrice;
}
