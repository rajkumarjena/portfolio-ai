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

import java.time.Instant;

/**
 * SHARE_V3 2-4: one demat account configured on the Share Holding
 * Configuration screen. The demat account number is the key for the client
 * and one demat account can have many investors.
 */
@Entity
@Table(name = "share_demat_account")
@Data
public class ShareDematAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Client client;

    @Column(length = 120)
    private String brokerName;

    /** SHARE_V3 4: any text of letters and numbers; the key for this client. */
    @Column(length = 120)
    private String dematAccountNumber;

    @Column(length = 1000)
    private String notes;

    /** SHARE_V3 8/9/10: exactly one primary demat account per client. */
    private boolean primaryDemat;

    private Instant createdAt;

    private Instant updatedAt;
}
