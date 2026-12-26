package com.artech.portfolio.share.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * SHARE_V1 A.4: a new stock entered in the draft row below the Holding Entry Grid.
 * SHARE_V2 3/4: in the bulk save, an existing row sends its id and a new row
 * sends a null id.
 */
@Data
public class ShareHoldingRequest {
    private Long id;
    private String isin;
    private String description;
    private BigDecimal currentBalance;
    private BigDecimal pledgeBalance;
    private BigDecimal avgBuyPrice;
    private BigDecimal closingPrice;
}
