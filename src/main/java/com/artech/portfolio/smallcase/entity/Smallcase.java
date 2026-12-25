package com.artech.portfolio.smallcase.entity;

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

/**
 * SC_V1: one smallcase owned by the signed-in client. The single-page report
 * (header, entry grid, footer) is computed from the transactions, investors,
 * valuations and realized gains linked to this row.
 */
@Entity
@Table(name = "smallcase")
@Data
public class Smallcase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Client client;

    /** SC_V3 #7: the scheme name. */
    private String name;

    /** SC_V3 #7: the smallcase providing company name. */
    private String companyName;

    /** SC_V3 #7: the broker (Groww, Zerodha, ...) that holds the shares. */
    private String brokerName;

    /** SC_V3 #7: optional demat account number. */
    private String dematAccountNumber;

    @Column(length = 1000)
    private String notes;

    /** SC_V2: header value entered by the user from the smallcase portal. */
    @Column(precision = 19, scale = 2)
    private BigDecimal realizedReturns;

    /** SC_V2: header value entered by the user from the smallcase portal. */
    @Column(precision = 19, scale = 2)
    private BigDecimal currentReturns;
}
