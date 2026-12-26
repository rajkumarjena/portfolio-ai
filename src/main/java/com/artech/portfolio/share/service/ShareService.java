package com.artech.portfolio.share.service;

import com.artech.portfolio.share.dto.ShareHoldingRequest;
import com.artech.portfolio.share.dto.ShareHoldingUpdateRequest;
import com.artech.portfolio.share.dto.ShareHoldingsView;
import com.artech.portfolio.share.dto.ShareImportRowRequest;
import com.artech.portfolio.share.dto.ShareImportRowView;

import java.util.List;

/** SHARE_V1: My Share Holdings and Import Share Price for the signed-in client. */
public interface ShareService {

    ShareHoldingsView holdings();

    ShareHoldingsView addHolding(ShareHoldingRequest request);

    /** SHARE_V2 3/4: saves modified rows and the new stock row in one call. */
    ShareHoldingsView saveHoldings(List<ShareHoldingRequest> requests);

    ShareHoldingsView updateHolding(Long holdingId, ShareHoldingUpdateRequest request);

    ShareHoldingsView deleteHolding(Long holdingId);

    ShareHoldingsView acceptHolding(Long holdingId);

    ShareHoldingsView rejectHolding(Long holdingId);

    List<ShareImportRowView> importRows();

    /** Reads the CDSL report PDF for the given DP ID and Client ID into the Import Entry Grid. */
    List<ShareImportRowView> importReport(byte[] pdfBytes, String dpId, String clientId);

    List<ShareImportRowView> updateImportRow(Long rowId, ShareImportRowRequest request);

    List<ShareImportRowView> acceptImportRow(Long rowId, ShareImportRowRequest request);

    List<ShareImportRowView> rejectImportRow(Long rowId);

    /** SHARE_V2 D/F: accepts every Import Entry Grid record at once. */
    List<ShareImportRowView> acceptAllImportRows(List<ShareImportRowRequest> items);

    /** SHARE_V2 E/F: removes every Import Entry Grid record at once. */
    List<ShareImportRowView> rejectAllImportRows();
}
