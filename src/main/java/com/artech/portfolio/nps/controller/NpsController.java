package com.artech.portfolio.nps.controller;

import com.artech.portfolio.nps.dto.NpsAccountRequest;
import com.artech.portfolio.nps.dto.NpsReport;
import com.artech.portfolio.nps.dto.NpsValuationRequest;
import com.artech.portfolio.nps.dto.NpsView;
import com.artech.portfolio.nps.service.NpsService;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/nps")
public class NpsController {

    private final NpsService npsService;

    public NpsController(NpsService npsService) {
        this.npsService = npsService;
    }

    @GetMapping
    public NpsView getView() {
        return npsService.getView();
    }

    @GetMapping("/report")
    public NpsReport getReport(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate targetDate,
            @RequestParam(required = false) Double monthlyContribution) {
        return npsService.report(date, targetDate, monthlyContribution);
    }

    @PostMapping("/account")
    public NpsView saveAccount(@RequestBody NpsAccountRequest details) {
        return npsService.saveAccount(details);
    }

    @PostMapping("/valuations")
    public NpsView saveValuation(@RequestBody NpsValuationRequest details) {
        return npsService.saveValuation(details);
    }

    @DeleteMapping("/valuations/{id}")
    public void deleteValuation(@PathVariable Long id) {
        npsService.deleteValuation(id);
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handle(RuntimeException ex) {
        HttpStatus status = ex.getMessage() != null && ex.getMessage().contains("not found")
                ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of("message", ex.getMessage()));
    }
}
