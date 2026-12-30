package com.artech.portfolio.share.controller;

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
import com.artech.portfolio.share.service.ShareService;
import com.artech.portfolio.report.dto.InvestmentReportView;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * SHARE_V1: the Shares API for the signed-in client.
 *
 * <ul>
 *   <li>{@code /api/shares/holdings} - My Share Holdings grid, add / edit /
 *       delete and Accept / Reject;</li>
 *   <li>{@code /api/shares/import} - Import Share Price: read the CDSL report
 *       into the Import Entry Grid, edit, Accept or Reject each record.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/shares")
public class ShareController {

    private final ShareService shareService;

    public ShareController(ShareService shareService) {
        this.shareService = shareService;
    }

    @GetMapping("/holdings")
    public ShareHoldingsView holdings() {
        return shareService.holdings();
    }

    @PostMapping("/holdings")
    public ShareHoldingsView addHolding(@RequestBody ShareHoldingRequest request) {
        return shareService.addHolding(request);
    }

    /** SHARE_V2 3/4: "Add and Save Changes" - new and modified rows in one transaction. */
    @PutMapping("/holdings")
    public ShareHoldingsView saveHoldings(@RequestBody List<ShareHoldingRequest> requests) {
        return shareService.saveHoldings(requests);
    }

    @PutMapping("/holdings/{id}")
    public ShareHoldingsView updateHolding(@PathVariable Long id,
                                           @RequestBody ShareHoldingUpdateRequest request) {
        return shareService.updateHolding(id, request);
    }

    @DeleteMapping("/holdings/{id}")
    public ShareHoldingsView deleteHolding(@PathVariable Long id) {
        return shareService.deleteHolding(id);
    }

    @PostMapping("/holdings/{id}/accept")
    public ShareHoldingsView acceptHolding(@PathVariable Long id) {
        return shareService.acceptHolding(id);
    }

    @PostMapping("/holdings/{id}/reject")
    public ShareHoldingsView rejectHolding(@PathVariable Long id) {
        return shareService.rejectHolding(id);
    }

    @GetMapping("/import")
    public List<ShareImportRowView> importRows() {
        return shareService.importRows();
    }

    /**
     * SHARE_V1 B.a: reads the uploaded CDSL report for the given DP ID and
     * Client ID. The file bytes stay in memory; the DP ID and Client ID are
     * never saved, logged or returned (SHARE_V1 B.g/h).
     */
    @PostMapping("/import")
    public List<ShareImportRowView> importReport(@RequestParam("file") MultipartFile file,
                                                 @RequestParam("dpId") String dpId,
                                                 @RequestParam("clientId") String clientId) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Select the CDSL report PDF to import");
        }
        try {
            return shareService.importReport(file.getBytes(), dpId, clientId);
        } catch (IOException e) {
            throw new IllegalArgumentException("Unable to read the uploaded CDSL report");
        }
    }

    @PutMapping("/import/{id}")
    public List<ShareImportRowView> updateImportRow(@PathVariable Long id,
                                                    @RequestBody ShareImportRowRequest request) {
        return shareService.updateImportRow(id, request);
    }

    @PostMapping("/import/{id}/accept")
    public List<ShareImportRowView> acceptImportRow(
            @PathVariable Long id,
            @RequestBody(required = false) ShareImportRowRequest request) {
        return shareService.acceptImportRow(id, request);
    }

    @DeleteMapping("/import/{id}")
    public List<ShareImportRowView> rejectImportRow(@PathVariable Long id) {
        return shareService.rejectImportRow(id);
    }

    /** SHARE_V2 D/F: Accept All - moves every Import Entry Grid record to My Share Holdings. */
    @PostMapping("/import/accept-all")
    public List<ShareImportRowView> acceptAllImportRows(
            @RequestBody(required = false) List<ShareImportRowRequest> items) {
        return shareService.acceptAllImportRows(items);
    }

    /** SHARE_V2 E/F: Reject All - removes every Import Entry Grid record. */
    @PostMapping("/import/reject-all")
    public List<ShareImportRowView> rejectAllImportRows() {
        return shareService.rejectAllImportRows();
    }

    /** SHARE_V3 5: saved demat account configurations for the client. */
    @GetMapping("/demat-accounts")
    public List<ShareDematAccountView> dematAccounts() {
        return shareService.dematAccounts();
    }

    /** SHARE_V3 3-10: save one demat account with its investors. */
    @PostMapping("/demat-accounts")
    public ShareDematAccountView saveDematAccount(@RequestBody ShareDematAccountRequest request) {
        return shareService.saveDematAccount(request);
    }

    /** SHARE_V4 #2: edit one saved demat account configuration. */
    @PutMapping("/demat-accounts/{id}")
    public ShareDematAccountView updateDematAccount(
            @PathVariable Long id, @RequestBody ShareDematAccountRequest request) {
        return shareService.updateDematAccount(id, request);
    }

    /** SHARE_V4 #5: Shares investment vs return report. */
    @GetMapping("/investment-report")
    public InvestmentReportView investmentReport(
            @RequestParam(required = false) Long investorId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return shareService.investmentReport(investorId, from, to);
    }

    /** SHARE_V3 a-c: Investor Mapping panel for the selected holding. */
    @GetMapping("/holdings/{id}/investor-mapping")
    public ShareInvestorMappingView investorMapping(@PathVariable Long id) {
        return shareService.investorMapping(id);
    }

    /** SHARE_V3 d-f: save the Investor Mapping rows for the selected holding. */
    @PutMapping("/holdings/{id}/investor-mapping")
    public ShareInvestorMappingView saveInvestorMapping(@PathVariable Long id,
                                                        @RequestBody ShareInvestorMappingRequest request) {
        return shareService.saveInvestorMapping(id, request);
    }

    // ------------------------------------------- SHARE_V6 market price feed --

    /** SHARE_V6: Market Share Price Feed grid for the signed-in client. */
    @GetMapping("/market-prices")
    public List<MarketPriceRowView> marketPrices() {
        return shareService.marketPriceFeed();
    }

    /** SHARE_V6 6: sends changed prices to Review Market Price Feed. */
    @PutMapping("/market-prices")
    public List<MarketPriceRowView> saveMarketPrices(
            @RequestBody(required = false) List<MarketPriceUpdateRequest> requests) {
        return shareService.saveMarketPrices(requests);
    }

    /** SHARE_V6 7: pending price updates - Supervisor or Admin only. */
    @GetMapping("/market-prices/review")
    public List<MarketPriceReviewRowView> marketPriceReview() {
        return shareService.marketPriceReviewFeed();
    }

    @PostMapping("/market-prices/review/{isin}/{clientId}/accept")
    public List<MarketPriceReviewRowView> acceptMarketPriceReview(@PathVariable String isin,
                                                                  @PathVariable Long clientId) {
        return shareService.acceptMarketPriceReview(isin, clientId);
    }

    @PostMapping("/market-prices/review/{isin}/{clientId}/reject")
    public List<MarketPriceReviewRowView> rejectMarketPriceReview(@PathVariable String isin,
                                                                  @PathVariable Long clientId) {
        return shareService.rejectMarketPriceReview(isin, clientId);
    }

    @PostMapping("/market-prices/review/accept-all")
    public List<MarketPriceReviewRowView> acceptAllMarketPriceReviews() {
        return shareService.acceptAllMarketPriceReviews();
    }

    @PostMapping("/market-prices/review/reject-all")
    public List<MarketPriceReviewRowView> rejectAllMarketPriceReviews() {
        return shareService.rejectAllMarketPriceReviews();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handle(IllegalArgumentException ex) {
        String message = ex.getMessage() == null ? "Request failed" : ex.getMessage();
        HttpStatus status = message.contains("not found")
                ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}
