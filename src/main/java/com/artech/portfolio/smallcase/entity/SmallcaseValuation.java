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
import java.time.LocalDate;

/**
 * SC_V1 sections 2 and 4: investor-wise market value on an as-of date. The
 * latest entry on or before the selected as-of date gives the investor's
 * "Current Invt + Return" (allocated current market value). The sum is the
 * header Current Value.
 */
@Entity
@Table(name = "smallcase_valuation")
@Data
public class SmallcaseValuation {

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

    private LocalDate asOfDate;

    @Column(precision = 19, scale = 2)
    private BigDecimal marketValue;

    @Column(length = 500)
    private String notes;
}
