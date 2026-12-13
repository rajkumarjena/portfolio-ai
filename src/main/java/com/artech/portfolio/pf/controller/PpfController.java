package com.artech.portfolio.pf.controller;

import com.artech.portfolio.pf.dto.PfForecast;
import com.artech.portfolio.pf.dto.PfForecastRequest;
import com.artech.portfolio.pf.dto.PpfReport;
import com.artech.portfolio.pf.dto.PpfView;
import com.artech.portfolio.pf.entity.PpfAccount;
import com.artech.portfolio.pf.entity.PpfDeposit;
import com.artech.portfolio.pf.entity.PpfRate;
import com.artech.portfolio.pf.service.PpfService;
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
@RequestMapping("/api/ppf")
public class PpfController {

    private final PpfService ppfService;

    public PpfController(PpfService ppfService) {
        this.ppfService = ppfService;
    }

    @GetMapping
    public PpfView getView() {
        return ppfService.getView();
    }

    @GetMapping("/report")
    public PpfReport getReport(@RequestParam(required = false) String financialYear) {
        return ppfService.report(financialYear);
    }

    @PostMapping("/forecast")
    public PfForecast forecast(@RequestBody PfForecastRequest request) {
        return ppfService.forecast(request);
    }

    @PostMapping("/account")
    public PpfAccount saveAccount(@RequestBody PpfAccount details) {
        return ppfService.saveAccount(details);
    }

    @PostMapping("/rates")
    public PpfRate saveRate(@RequestBody PpfRate details) {
        return ppfService.saveRate(details);
    }

    @DeleteMapping("/rates/{id}")
    public void deleteRate(@PathVariable Long id) {
        ppfService.deleteRate(id);
    }

    @PostMapping("/deposits")
    public PpfDeposit addDeposit(@RequestBody PpfDeposit details) {
        return ppfService.addDeposit(details);
    }

    @DeleteMapping("/deposits/{id}")
    public void deleteDeposit(@PathVariable Long id) {
        ppfService.deleteDeposit(id);
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handle(RuntimeException ex) {
        HttpStatus status = ex.getMessage() != null && ex.getMessage().contains("not found")
                ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of("message", ex.getMessage()));
    }
}
