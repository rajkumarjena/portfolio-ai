package com.artech.portfolio.pf.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.ConstraintMode;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.Data;

import java.time.LocalDate;

/**
 * FIX_INCOME_V2 #2, #8, #9: a passbook transaction - a monthly contribution, a
 * transfer-in / VDR from an earlier employer, or a withdrawal.
 */
@Entity
@Data
public class EpfContribution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private EpfAccount account;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public Long getAccountId() {
        return account == null ? null : account.getId();
    }

    private LocalDate contributionDate;

    /** CONTRIBUTION, TRANSFER_IN or WITHDRAWAL. */
    private String transactionType;

    private double employeeShare;
    private double employerShare;
    private double vpf;
    private String notes;

    /** Employee share plus VPF - both sit in the employee passbook column. */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public double getEmployeeTotal() {
        return employeeShare + vpf;
    }

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public double getTotal() {
        return employeeShare + employerShare + vpf;
    }
}
