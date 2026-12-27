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

/**
 * SHARE_V3 4/7: one investor of a demat account. Exactly one investor of
 * each demat account is the primary investor. SHARE_V4 #1: the investor
 * references a client id (the signed-in client or a family member), not text.
 */
@Entity
@Table(name = "share_demat_investor")
@Data
public class ShareDematInvestor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "demat_account_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private ShareDematAccount dematAccount;

    /** SHARE_V4 #1: the investor is the signed-in client or a family member. */
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Client client;

    /** SHARE_V3 7/10: the primary investor of this demat account. */
    private boolean primaryInvestor;

    private int sortOrder;

    public Long getClientId() {
        return client == null ? null : client.getId();
    }

    public String getName() {
        return client == null ? null : client.getName();
    }
}
