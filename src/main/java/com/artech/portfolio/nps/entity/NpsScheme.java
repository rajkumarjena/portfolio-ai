package com.artech.portfolio.nps.entity;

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

/**
 * APY-NPS.md 4: one NPS scheme and the share of the monthly contribution that
 * goes into it. The shares of all schemes of an account add up to 100%.
 */
@Entity
@Data
public class NpsScheme {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private NpsAccount account;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public Long getAccountId() {
        return account == null ? null : account.getId();
    }

    /** Scheme name, for example NPS TRUST- A/C HDFC ... SCHEME E - TIER I POP. */
    private String schemeName;

    /** Share of each monthly contribution, in percent. */
    private double contributionPercent;

    private int sortOrder;
}
