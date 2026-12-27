package com.artech.portfolio.share.entity;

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

/**
 * SHARE_V3 a-f: Investor Mapping of one My Share Holdings record. A stock can
 * map its shares to one or more investors of a configured demat account.
 */
@Entity
@Table(name = "share_holding_investor")
@Data
public class ShareHoldingInvestor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "holding_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private ShareHolding holding;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "demat_account_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private ShareDematAccount dematAccount;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "investor_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private ShareDematInvestor investor;

    @Column(precision = 19, scale = 4)
    private BigDecimal shares;

    /** SHARE_V5: Primary Market(IPO) or Secondary Market. Default is Secondary Market. */
    @Column(name = "holding_type", length = 50)
    private String holdingType = "Secondary Market";

    private int sortOrder;
}
