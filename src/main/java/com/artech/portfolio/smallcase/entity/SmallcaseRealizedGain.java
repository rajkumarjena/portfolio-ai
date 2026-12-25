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
 * SC_V1 section 2: net realized gains / losses on an as-of date (dividends
 * excluded). The sum of all entries up to the selected as-of date is the
 * Realized Returns tile.
 */
@Entity
@Table(name = "smallcase_realized_gain")
@Data
public class SmallcaseRealizedGain {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "smallcase_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Smallcase smallcase;

    private LocalDate asOfDate;

    @Column(precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(length = 500)
    private String notes;
}
