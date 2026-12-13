package com.artech.portfolio.pf.entity;

import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.pf.util.PfConstants;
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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;

import java.time.LocalDate;

/**
 * FIX_INCOME_V1 2b-i: the PPF account held with a bank such as SBI.
 * One account per client.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = "client_id"))
@Data
public class PpfAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Client client;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public String getClientPan() {
        return client == null ? null : client.getPan();
    }

    private String accountNumber;
    private String bankName;
    private LocalDate openingDate;
    private double openingBalance;
    /** Annual rate in percent; the default is the current 7.1% PPF rate. */
    private double interestRate = PfConstants.PPF_DEFAULT_INTEREST_RATE;
    /** ACTIVE or EXTENDED after the 15-year lock-in. */
    private String status = PfConstants.STATUS_ACTIVE;
    /** Number of five-year extension blocks after maturity. */
    private int extensionYears;
    private String notes;
}
