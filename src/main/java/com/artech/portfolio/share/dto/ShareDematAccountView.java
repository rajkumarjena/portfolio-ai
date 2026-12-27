package com.artech.portfolio.share.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class ShareDematAccountView {
    private Long id;
    private String brokerName;
    private String dematAccountNumber;
    private String notes;
    private boolean primaryDemat;
    private List<ShareDematInvestorView> investors = new ArrayList<>();
}
