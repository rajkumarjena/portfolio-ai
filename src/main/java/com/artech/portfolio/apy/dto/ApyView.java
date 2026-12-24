package com.artech.portfolio.apy.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * APY-NPS.md 1: the APY entry screen view - the account header from the
 * statement, the bank accounts the client can link, and the live totals as of
 * today so the page can update them on reload.
 */
@Data
public class ApyView {

    private boolean configured;

    private String pran;
    private LocalDate registrationDate;
    private LocalDate dateOfBirth;
    private String memberName;
    private String iraStatus;
    private String nomineeName;
    private double nomineePercentage;
    private String mobile;
    private String email;

    private Long bankAccountId;
    private String bankName;
    private String savingBankAccountNumber;
    private String apyBankName;
    private String apyBankAccountNumber;
    private String apyBankBranch;
    private String apyBankBranchAddress;
    private String apySpRegNo;

    private double pensionAmount;
    private double contributionAmount;
    private String periodicity;
    private double interestRate;
    private LocalDate contributionStartDate;
    private String notes;

    /** Live totals as of today, so the entry page shows the effect at once. */
    private LocalDate asOn;
    private int totalContributions;
    private double totalContribution;
    private double currentValue;
    private double gain;

    /** Bank accounts of the signed-in client, so the bank is picked, not typed. */
    private List<BankOption> bankAccounts = new ArrayList<>();

    @Data
    public static class BankOption {
        private Long id;
        private String bankName;
        private String accountNumber;
        private String ifsc;
    }
}
