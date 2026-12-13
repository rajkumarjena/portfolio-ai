package com.artech.portfolio.pf.dto;

import com.artech.portfolio.pf.entity.PpfDeposit;
import com.artech.portfolio.pf.entity.PpfInterestCredit;
import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * FIX_INCOME_V1 2b-iii: PPF returns, maturity and the yearly deposit limit,
 * computed on the server.
 */
@Data
public class PpfView {

    private boolean configured;
    private String accountNumber;
    private String bankName;
    private LocalDate openingDate;
    private double openingBalance;
    private double interestRate;
    private String status;
    private int extensionYears;
    private String notes;

    private LocalDate maturityDate;
    private boolean matured;
    private int lockInYears;

    private double depositsTotal;
    private double interestTotal;
    private double currentBalance;

    private String financialYear;
    private double financialYearDeposits;
    private double financialYearLimit;
    private double financialYearRemaining;

    private List<PpfDeposit> deposits = new ArrayList<>();
    private List<PpfInterestCredit> interestCredits = new ArrayList<>();
}
