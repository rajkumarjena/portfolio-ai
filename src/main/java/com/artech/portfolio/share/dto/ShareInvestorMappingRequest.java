package com.artech.portfolio.share.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** SHARE_V3 f: all Investor Mapping rows for one selected holding. */
@Data
public class ShareInvestorMappingRequest {
    private List<ShareInvestorMappingRowRequest> rows = new ArrayList<>();
}
