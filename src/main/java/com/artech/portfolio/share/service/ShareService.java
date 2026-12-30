package com.artech.portfolio.share.service;

import com.artech.portfolio.share.dto.MarketPriceReviewRowView;
import com.artech.portfolio.share.dto.MarketPriceRowView;
import com.artech.portfolio.share.dto.MarketPriceUpdateRequest;
import com.artech.portfolio.share.dto.ShareDematAccountRequest;
import com.artech.portfolio.share.dto.ShareDematAccountView;
import com.artech.portfolio.share.dto.ShareHoldingRequest;
import com.artech.portfolio.share.dto.ShareHoldingUpdateRequest;
import com.artech.portfolio.share.dto.ShareHoldingsView;
import com.artech.portfolio.share.dto.ShareImportRowRequest;
import com.artech.portfolio.share.dto.ShareImportRowView;
import com.artech.portfolio.share.dto.ShareInvestorMappingRequest;
import com.artech.portfolio.share.dto.ShareInvestorMappingView;
import com.artech.portfolio.report.dto.InvestmentReportView;

import java.time.LocalDate;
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

    /** SHARE_V3 5: saved demat accounts for Share Holding Configuration. */
    List<ShareDematAccountView> dematAccounts();

    /** SHARE_V3 3-10: save a demat account with its investors. */
    ShareDematAccountView saveDematAccount(ShareDematAccountRequest request);

    /** SHARE_V4 #2: edit a saved demat account configuration. */
    ShareDematAccountView updateDematAccount(Long accountId, ShareDematAccountRequest request);

    /** SHARE_V3 a-c: Investor Mapping panel for one My Share Holdings row. */
    ShareInvestorMappingView investorMapping(Long holdingId);

    /** SHARE_V3 d-f: save the Investor Mapping panel rows for one holding. */
    ShareInvestorMappingView saveInvestorMapping(Long holdingId, ShareInvestorMappingRequest request);

    /** SHARE_V4 #5: Shares investment vs current value report. */
    InvestmentReportView investmentReport(Long investorId, LocalDate from, LocalDate to);

    /** SHARE_V6 13/14: Market Share Price Feed grid for the signed-in client. */
    List<MarketPriceRowView> marketPriceFeed();

    /** SHARE_V6 6: sends the client's changed prices to Review Market Price Feed. */
    List<MarketPriceRowView> saveMarketPrices(List<MarketPriceUpdateRequest> requests);

    /** SHARE_V6 7: pending price updates for a Supervisor or Admin reviewer. */
    List<MarketPriceReviewRowView> marketPriceReviewFeed();

    /** SHARE_V6 6/7: accepts one pending price update and updates the global price. */
    List<MarketPriceReviewRowView> acceptMarketPriceReview(String isin, Long clientId);

    /** SHARE_V6 6/7: rejects one pending price update. */
    List<MarketPriceReviewRowView> rejectMarketPriceReview(String isin, Long clientId);

    /** SHARE_V6 7: accepts every pending price update. */
    List<MarketPriceReviewRowView> acceptAllMarketPriceReviews();

    /** SHARE_V6 7: rejects every pending price update. */
    List<MarketPriceReviewRowView> rejectAllMarketPriceReviews();
}
