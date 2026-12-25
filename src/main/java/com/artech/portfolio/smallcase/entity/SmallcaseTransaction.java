package com.artech.portfolio.smallcase.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.ConstraintMode;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * SC_V1 section 3: one grid row. The row is a transaction (investment, cash
 * event, dividend, reinvestment). Current Investment is legacy allocated data
 * (section 3 note) and stays an explicit stored value until its rule is
 * confirmed. Deletes are soft deletes so the audit trail is kept.
 */
@Entity
@Table(name = "smallcase_transaction")
@Data
public class SmallcaseTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "smallcase_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Smallcase smallcase;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "investor_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private SmallcaseInvestor investor;

    /** Column 3: investment type. One of NEW_INVESTMENT, SIP or REBALANCE. */
    private String investmentType;

    /** Column 1: investment transaction date. */
    private LocalDate investmentDate;

    /** Column 3: external contribution. Zero permitted for adjustment rows. */
    @Column(precision = 19, scale = 2)
    private BigDecimal moneyPutIn;

    /** Column 4: smallcase charge. */
    @Column(precision = 19, scale = 2)
    private BigDecimal smcCharge;

    /** Column 5: brokerage. */
    @Column(precision = 19, scale = 2)
    private BigDecimal brokerage;

    /** Column 7: date of the linked reinvestment / cash movement. */
    private LocalDate reinvestDate;

    /** Column 8: signed reinvestment amount. */
    @Column(precision = 19, scale = 2)
    private BigDecimal reinvestAmount;

    /** Column 9: legacy current investment allocation (mapped, not derived). */
    @Column(precision = 19, scale = 2)
    private BigDecimal currentInvestment;

    /** Column 10: date the dividend was paid or credited. */
    private LocalDate dividendDate;

    /** Column 11: dividend amount. */
    @Column(precision = 19, scale = 2)
    private BigDecimal dividendAmount;

    @Column(length = 500)
    private String notes;

    @Column(columnDefinition = "boolean not null default 0")
    private boolean deleted;

    private Instant createdAt;

    private Instant updatedAt;
}
