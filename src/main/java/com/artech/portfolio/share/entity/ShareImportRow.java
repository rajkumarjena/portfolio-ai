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
import java.time.LocalDate;

/**
 * SHARE_V1 B: one record in the Import Share Price entry grid, read from the
 * CDSL report and waiting for the user's Accept or Reject. The DP ID, Client ID
 * and the report file are not stored here (SHARE_V1 B.g/h).
 */
@Entity
@Table(name = "share_import_row")
@Data
public class ShareImportRow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Client client;

    @Column(length = 255)
    private String isin;

    @Column(length = 500)
    private String description;

    @Column(precision = 19, scale = 4)
    private BigDecimal currentBalance;

    @Column(precision = 19, scale = 4)
    private BigDecimal pledgeBalance;

    @Column(precision = 19, scale = 4)
    private BigDecimal closingPrice;

    /** SHARE_V6 4/11: last date of the CDSL statement period. */
    private LocalDate statementDate;

    private Integer sortOrder;
}
