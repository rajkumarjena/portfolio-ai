package com.artech.portfolio.share.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** SHARE_V1 A: My Share Holdings - the Holding Entry Grid and its Total row. */
@Data
public class ShareHoldingsView {
    private List<ShareHoldingRowView> rows = new ArrayList<>();
    private ShareTotalsView totals = new ShareTotalsView();
}
