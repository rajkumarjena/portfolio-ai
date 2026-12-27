package com.artech.portfolio.share.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** SHARE_V3 3/8: fields of the Share Holding Configuration screen. */
@Data
public class ShareDematAccountRequest {
    private String brokerName;
    private String dematAccountNumber;
    private String notes;
    /** SHARE_V3 8: mark this demat account as the primary demat account. */
    private boolean primaryDemat;
    private List<ShareDematInvestorRequest> investors = new ArrayList<>();
}
