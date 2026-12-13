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
 * FIX_INCOME_V3 #4: one declared PPF interest rate and the day it starts to
 * apply, normally 1 April. Each financial year uses the newest rate declared
 * on or before its first day, so an old year keeps the old rate.
 */
@Entity
@Data
public class PpfRate {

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

    /** First day the rate applies, normally 1 April of a financial year. */
    private LocalDate effectiveDate;

    private double interestRate;
    private String notes;
}
