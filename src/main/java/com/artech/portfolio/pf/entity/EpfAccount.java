package com.artech.portfolio.pf.entity;

import com.artech.portfolio.client.entity.Client;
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
 * FIX_INCOME_V2 #5: the EPF account fed once from the passbook - the employee
 * and employer balances carried forward from the last financial year, interest
 * included. Every later entry is logged from the contribution screen.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = "client_id"))
@Data
public class EpfAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Owner, always bound from the session - never accepted from the request. */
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

    /** Universal Account Number printed on the EPF passbook. */
    private String uan;
    private String employerName;

    /** Day the carried-forward balances belong to, normally 31 March. */
    private LocalDate openingDate;

    // columnDefinition matters: SQLite refuses to ADD a NOT NULL column without a
    // default, so an existing passbook upgrades without a manual migration.
    /** Employee share plus VPF carried forward, interest included. */
    @Column(columnDefinition = "float not null default 0")
    private double openingEmployeeBalance;

    /** Employer share carried forward, interest included. */
    @Column(columnDefinition = "float not null default 0")
    private double openingEmployerBalance;

    private String notes;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public double getOpeningBalance() {
        return openingEmployeeBalance + openingEmployerBalance;
    }
}
