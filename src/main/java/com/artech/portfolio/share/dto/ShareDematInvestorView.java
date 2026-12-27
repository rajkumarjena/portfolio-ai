package com.artech.portfolio.share.dto;

import lombok.Data;

@Data
public class ShareDematInvestorView {
    private Long id;
    private String name;
    private boolean primaryInvestor;
}
