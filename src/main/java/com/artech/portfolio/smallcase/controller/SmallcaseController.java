package com.artech.portfolio.smallcase.controller;

import com.artech.portfolio.smallcase.dto.SmallcaseCreateRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseInvestorRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseInvestorView;
import com.artech.portfolio.smallcase.dto.SmallcaseListItem;
import com.artech.portfolio.smallcase.dto.SmallcaseRealizedRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseReportView;
import com.artech.portfolio.smallcase.dto.SmallcaseRowView;
import com.artech.portfolio.smallcase.dto.SmallcaseTransactionRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseUpdateRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseValuationRequest;
import com.artech.portfolio.smallcase.service.SmallcaseService;
import com.artech.portfolio.report.dto.InvestmentReportView;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * SC_V1 section 6: the smallcase API for the signed-in client.
 *
 * <ul>
 *   <li>{@code GET /api/smallcases} - the client's smallcases;</li>
 *   <li>{@code GET /api/smallcases/{id}/report?asOf=YYYY-MM-DD} - header,
 *       rows, totals and investor summary;</li>
 *   <li>{@code GET /api/smallcases/{id}/export?asOf=YYYY-MM-DD} - Excel file;</li>
 *   <li>POST / PUT / DELETE transaction rows, valuations and realized gains.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/smallcases")
public class SmallcaseController {

    private final SmallcaseService smallcaseService;

    public SmallcaseController(SmallcaseService smallcaseService) {
        this.smallcaseService = smallcaseService;
    }

    @GetMapping
    public List<SmallcaseListItem> list() {
        return smallcaseService.list();
    }

    @PostMapping
    public SmallcaseListItem create(@RequestBody SmallcaseCreateRequest request) {
        return smallcaseService.create(request);
    }

    /** SC_V4 #1: edit a saved scheme from the Smallcase Setup screen. */
    @PutMapping("/{id}")
    public SmallcaseListItem update(@PathVariable Long id,
                                    @RequestBody SmallcaseUpdateRequest request) {
        return smallcaseService.update(id, request);
    }

    @PostMapping("/{id}/investors")
    public SmallcaseInvestorView addInvestor(@PathVariable Long id,
                                             @RequestBody SmallcaseInvestorRequest request) {
        return smallcaseService.addInvestor(id, request);
    }

    /** SHARE_V4 #5: Smallcase investment vs return report (all schemes). */
    @GetMapping("/investment-report")
    public InvestmentReportView investmentReport(
            @RequestParam(required = false) Long investorId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return smallcaseService.investmentReport(investorId, from, to);
    }

    @GetMapping("/{id}/report")
    public SmallcaseReportView report(
            @PathVariable Long id,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return smallcaseService.report(id, asOf);
    }

    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> export(
            @PathVariable Long id,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        SmallcaseReportView report = smallcaseService.report(id, asOf);
        byte[] bytes = smallcaseService.excel(id, asOf);
        String safeName = report.getName() == null ? "smallcase"
                : report.getName().replaceAll("[^A-Za-z0-9]+", "-").toLowerCase();
        String fileName = "smallcase-" + safeName + "-" + report.getAsOf() + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + fileName + "\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @PostMapping("/{id}/transactions")
    public SmallcaseRowView addTransaction(@PathVariable Long id,
                                           @RequestBody SmallcaseTransactionRequest request) {
        return smallcaseService.addTransaction(id, request);
    }

    @PutMapping("/{id}/transactions/{transactionId}")
    public SmallcaseRowView updateTransaction(@PathVariable Long id,
                                              @PathVariable Long transactionId,
                                              @RequestBody SmallcaseTransactionRequest request) {
        return smallcaseService.updateTransaction(id, transactionId, request);
    }

    @DeleteMapping("/{id}/transactions/{transactionId}")
    public Map<String, Object> deleteTransaction(@PathVariable Long id,
                                                 @PathVariable Long transactionId) {
        smallcaseService.deleteTransaction(id, transactionId);
        return Map.of("deleted", true);
    }

    @PostMapping("/{id}/valuations")
    public SmallcaseReportView saveValuation(@PathVariable Long id,
                                             @RequestBody SmallcaseValuationRequest request) {
        return smallcaseService.saveValuation(id, request);
    }

    @PostMapping("/{id}/current-returns")
    public SmallcaseReportView saveCurrentReturns(@PathVariable Long id,
                                                  @RequestBody SmallcaseRealizedRequest request) {
        return smallcaseService.saveCurrentReturns(id, request);
    }

    @PostMapping("/{id}/realized-gains")
    public SmallcaseReportView saveRealizedGain(@PathVariable Long id,
                                                 @RequestBody SmallcaseRealizedRequest request) {
        return smallcaseService.saveRealizedGain(id, request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handle(IllegalArgumentException ex) {
        String message = ex.getMessage() == null ? "Request failed" : ex.getMessage();
        HttpStatus status = message.contains("not found")
                ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}
