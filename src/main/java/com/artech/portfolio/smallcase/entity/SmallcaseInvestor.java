package com.artech.portfolio.smallcase.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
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

/**
 * SC_V1 section 3: the Name column of the entry grid is an investor dropdown.
 * Investors are configured per smallcase (for example Raj and Anju).
 */
@Entity
@Table(name = "smallcase_investor")
@Data
public class SmallcaseInvestor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "smallcase_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Smallcase smallcase;

    private String name;

    private int sortOrder;
}
