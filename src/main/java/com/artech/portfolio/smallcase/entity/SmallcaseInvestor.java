package com.artech.portfolio.smallcase.entity;

import com.artech.portfolio.client.entity.Client;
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
 * SHARE_V4 #3: an investor now references the client id of the signed-in
 * client or one of their family members, not a free-text name.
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

    /** SHARE_V4 #3: the investor is the signed-in client or a family member. */
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Client client;

    private int sortOrder;

    public Long getClientId() {
        return client == null ? null : client.getId();
    }

    public String getName() {
        return client == null ? null : client.getName();
    }
}
