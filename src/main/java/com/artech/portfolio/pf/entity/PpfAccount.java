package com.artech.portfolio.pf.entity;

import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.pf.util.PfConstants;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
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
import jakarta.persistence.UniqueConstraint;
import lombok.Data;

import java.time.LocalDate;

/**
 * FIX_INCOME_V3 #2: the PPF account header taken from the bank statement -
 * account number, the client bank account it belongs to, account open date,
 * maturity date, nominee and status.
 *
 * <p>The carried-forward balance is the closing balance of the last closed
 * financial year, so the yearly report can start from it the way the bank
 * statement starts from "Brought Forward".</p>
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

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public String getMemberName() {
        return client == null ? null : client.getName();
    }

    /** PPF account number printed on the statement. */
    private String accountNumber;

    /** Id of the client bank account that holds this PPF account. */
    private Long bankAccountId;

    /** Bank name copied from the picked bank account, so older rows still show it. */
    private String bankName;

    /** Nominee registered with the bank, for example Y or N. */
    private String nominee;

    /** OPEN or CLOSED. */
    private String status = PfConstants.PPF_STATUS_OPEN;

    /** Day the bank opened the PPF account. */
    private LocalDate accountOpenDate;

    /** Day the account reaches maturity; empty means open date plus 15 years. */
    private LocalDate maturityDate;

    /** Day the carried-forward balance belongs to, normally 31 March. */
    private LocalDate openingDate;

    // SQLite refuses to ADD a NOT NULL column without a default.
    /** Balance brought forward from the last closed financial year, interest included. */
    @Column(columnDefinition = "float not null default 0")
    private double openingBalance;

    private String notes;
}
