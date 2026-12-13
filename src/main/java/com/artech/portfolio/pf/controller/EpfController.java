package com.artech.portfolio.pf.controller;

import com.artech.portfolio.pf.dto.EpfReport;
import com.artech.portfolio.pf.dto.EpfSyncResult;
import com.artech.portfolio.pf.dto.EpfView;
import com.artech.portfolio.pf.dto.PfForecast;
import com.artech.portfolio.pf.dto.PfForecastRequest;
import com.artech.portfolio.pf.entity.EpfAccount;
import com.artech.portfolio.pf.entity.EpfContribution;
import com.artech.portfolio.pf.entity.EpfRate;
import com.artech.portfolio.pf.service.EpfService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/epf")
public class EpfController {

    private final EpfService epfService;

    public EpfController(EpfService epfService) {
        this.epfService = epfService;
    }

    @GetMapping
    public EpfView getView() {
        return epfService.getView();
    }

    @GetMapping("/report")
    public EpfReport getReport(@RequestParam(required = false) String financialYear) {
        return epfService.report(financialYear);
    }

    @PostMapping("/forecast")
    public PfForecast forecast(@RequestBody PfForecastRequest request) {
        return epfService.forecast(request);
    }

    @PostMapping("/account")
    public EpfAccount saveAccount(@RequestBody EpfAccount details) {
        return epfService.saveAccount(details);
    }

    @PostMapping("/rates")
    public EpfRate saveRate(@RequestBody EpfRate details) {
        return epfService.saveRate(details);
    }

    @DeleteMapping("/rates/{id}")
    public void deleteRate(@PathVariable Long id) {
        epfService.deleteRate(id);
    }

    @PostMapping("/contributions")
    public EpfContribution addContribution(@RequestBody EpfContribution details) {
        return epfService.addContribution(details);
    }

    @DeleteMapping("/contributions/{id}")
    public void deleteContribution(@PathVariable Long id) {
        epfService.deleteContribution(id);
    }

    @PostMapping("/contributions/sync")
    public EpfSyncResult syncContributions() {
        return epfService.syncContributions();
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handle(RuntimeException ex) {
        HttpStatus status = ex.getMessage() != null && ex.getMessage().contains("not found")
                ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of("message", ex.getMessage()));
    }
}
