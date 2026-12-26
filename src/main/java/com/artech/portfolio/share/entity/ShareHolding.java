package com.artech.portfolio.share.entity;

import com.artech.portfolio.client.entity.Client;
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

/**
 * SHARE_V1 A: one stock in the My Share Holdings entry grid.
 *
 * <p>The values shown in the grid are the main columns. When the Import Share
 * Price screen moves a record into the grid, the row waits for the user's
 * Accept or Reject: {@code pendingType} is INSERT or UPDATE, and for an UPDATE
 * the previous accepted values are kept in the {@code previous*} columns so
 * Reject can put them back.</p>
 */
@Entity
@Table(name = "share_holding")
@Data
public class ShareHolding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Client client;

    /** SHARE_V1 A.3: the stock is identified by its ISIN. */
    @Column(length = 255)
    private String isin;

    @Column(length = 500)
    private String description;

    @Column(precision = 19, scale = 4)
    private BigDecimal currentBalance;

    @Column(precision = 19, scale = 4)
    private BigDecimal pledgeBalance;

    @Column(precision = 19, scale = 4)
    private BigDecimal avgBuyPrice;

    @Column(precision = 19, scale = 4)
    private BigDecimal closingPrice;

    /** SHARE_V1 A.12/13: INSERT or UPDATE waiting for Accept / Reject; null when settled. */
    @Column(length = 10)
    private String pendingType;

    /** Accepted values saved while an UPDATE waits for review (Reject restores them). */
    @Column(length = 500)
    private String previousDescription;

    @Column(precision = 19, scale = 4)
    private BigDecimal previousCurrentBalance;

    @Column(precision = 19, scale = 4)
    private BigDecimal previousPledgeBalance;

    @Column(precision = 19, scale = 4)
    private BigDecimal previousClosingPrice;

    private Instant createdAt;

    private Instant updatedAt;
}
