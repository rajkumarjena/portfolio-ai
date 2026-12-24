package com.artech.portfolio.apy.controller;

import com.artech.portfolio.apy.dto.ApyReport;
import com.artech.portfolio.apy.dto.ApyView;
import com.artech.portfolio.apy.entity.ApyAccount;
import com.artech.portfolio.apy.service.ApyService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/apy")
public class ApyController {

    private final ApyService apyService;

    public ApyController(ApyService apyService) {
        this.apyService = apyService;
    }

    @GetMapping
    public ApyView getView() {
        return apyService.getView();
    }

    @GetMapping("/report")
    public ApyReport getReport(
            @RequestParam(required = false) String financialYear,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return apyService.report(financialYear, from, to);
    }

    @PostMapping("/account")
    public ApyAccount saveAccount(@RequestBody ApyAccount details) {
        return apyService.saveAccount(details);
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handle(RuntimeException ex) {
        HttpStatus status = ex.getMessage() != null && ex.getMessage().contains("not found")
                ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of("message", ex.getMessage()));
    }
}
