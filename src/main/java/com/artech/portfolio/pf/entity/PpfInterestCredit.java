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
 * FIX_INCOME_V1 2b-iii: the annual PPF interest that the bank credits.
 */
@Entity
@Data
public class PpfInterestCredit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private PpfAccount account;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public Long getAccountId() {
        return account == null ? null : account.getId();
    }

    /** Financial year label, for example 2025-26. */
    private String financialYear;
    private double interestAmount;
    private LocalDate creditedDate;
    private String notes;
}
