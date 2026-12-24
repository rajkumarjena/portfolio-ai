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

import java.time.LocalDate;

/**
 * APY-NPS.md 6, 8: one recorded NPS valuation date. On that date each scheme
 * has its total units and the NAV of the day (see {@link NpsValuationLine}),
 * and the statement total contribution so far. Until a new date is recorded,
 * the NAV of this date is used for later monthly contributions.
 */
@Entity
@Data
public class NpsValuation {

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

    private LocalDate valuationDate;

    /** Total contribution as on this date, copied from the statement. */
    private double totalContribution;

    private String notes;
}
