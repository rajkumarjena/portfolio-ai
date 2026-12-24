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
 * APY-NPS.md 6: the total units of one scheme and the NAV (unit value) of that
 * scheme on one recorded valuation date.
 */
@Entity
@Data
public class NpsValuationLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "valuation_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private NpsValuation valuation;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scheme_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private NpsScheme scheme;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public Long getSchemeId() {
        return scheme == null ? null : scheme.getId();
    }

    /** Total units held in this scheme on the valuation date. */
    private double units;

    /** NAV (unit value) of this scheme on the valuation date. */
    private double nav;
}
