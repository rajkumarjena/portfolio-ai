package com.artech.portfolio.pf.dto;

import com.artech.portfolio.pf.entity.EpfContribution;
import com.artech.portfolio.pf.entity.EpfRate;
import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * FIX_INCOME_V2: the account feed and the logged transactions, shared by the
 * EPF account screen and the contribution screen.
 */
@Data
public class EpfView {

    private boolean configured;
    private String uan;
    private String employerName;
    private String memberName;
    private LocalDate openingDate;
    private double openingEmployeeBalance;
    private double openingEmployerBalance;
    private double openingBalance;
    private String notes;

    private double employeeShareTotal;
    private double employerShareTotal;
    private double vpfTotal;
    private double transferInTotal;
    private double withdrawalTotal;
    private double contributionTotal;

    private List<EpfContribution> contributions = new ArrayList<>();
    private List<EpfRate> rates = new ArrayList<>();
}
