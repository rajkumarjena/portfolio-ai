package com.artech.portfolio.nps.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * APY-NPS.md 2-5: what the NPS setup form sends - the account details, the
 * monthly contribution, the XIRR % and the schemes with their contribution %.
 */
@Data
public class NpsAccountRequest {

    private String pran;
    private LocalDate pranGeneratedDate;
    private String popName;
    private String popRegNo;
    private String corporateName;
    private String corporateNo;
    private String tierStatus;
    private String investmentOption;
    private String nomineeName;
    private double nomineePercentage;
    private double monthlyContribution;
    private LocalDate contributionStartDate;
    private double xirrPercent;
    private String notes;

    private List<SchemeRequest> schemes = new ArrayList<>();

    @Data
    public static class SchemeRequest {
        private String schemeName;
        private double contributionPercent;
    }
}
