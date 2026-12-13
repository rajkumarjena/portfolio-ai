package com.artech.portfolio.pf.dto;

import com.artech.portfolio.pf.entity.PpfDeposit;
import com.artech.portfolio.pf.entity.PpfRate;
import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * FIX_INCOME_V3: the PPF account header, the carried-forward balance, the bank
 * accounts the client can pick from, the yearly deposit limit and the declared
 * rates - shared by the three PPF screens.
 */
@Data
public class PpfView {

    private boolean configured;
    private String accountNumber;
    private Long bankAccountId;
    private String bankName;
    private String memberName;
    private String nominee;
    private String status;
    private LocalDate accountOpenDate;
    private LocalDate maturityDate;
    private boolean matured;

    private LocalDate openingDate;
    private double openingBalance;

    private double depositsTotal;
    private double interestTotal;
    private double currentBalance;

    private String financialYear;
    private double financialYearDeposits;
    private double financialYearLimit;
    private double financialYearRemaining;

    private List<PpfDeposit> deposits = new ArrayList<>();
    private List<PpfRate> rates = new ArrayList<>();
    /** Bank accounts of the signed-in client, so the bank name is picked, not typed. */
    private List<BankOption> bankAccounts = new ArrayList<>();

    @Data
    public static class BankOption {
        private Long id;
        private String bankName;
        private String accountNumber;
        private String ifsc;
    }
}
