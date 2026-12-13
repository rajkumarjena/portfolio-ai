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
 * FIX_INCOME_V1 2b-ii: a lump sum or monthly deposit into the PPF account.
 */
@Entity
@Data
public class PpfDeposit {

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

    private LocalDate depositDate;
    private double amount;
    /** LUMP_SUM or MONTHLY. */
    private String depositType;
    private String notes;
}
