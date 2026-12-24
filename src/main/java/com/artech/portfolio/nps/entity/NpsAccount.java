package com.artech.portfolio.nps.entity;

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
 * APY-NPS.md 2, 3, 5, 8: the National Pension System Tier I account opened
 * through HDFC Pension Management Company Limited, with the monthly salary
 * deduction, the XIRR % and the header details copied from the NPS statement.
 *
 * <p>One NPS account per client. The owner is always bound from the session.</p>
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = "client_id"))
@Data
public class NpsAccount {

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

    /** PRAN printed on the statement. */
    private String pran;
    /** PRAN Generated Date printed on the statement, for example 22-Sep-2021. */
    private LocalDate pranGeneratedDate;

    /** POP Name, for example HDFC PENSION MANAGEMENT COMPANY LIMITED. */
    private String popName;
    private String popRegNo;
    /** Corporate / Aggregator details printed on the statement. */
    private String corporateName;
    private String corporateNo;

    /** Tier I Status, for example Active. */
    private String tierStatus;
    /** Investment Option, for example Active Choice. */
    private String investmentOption;

    private String nomineeName;
    @Column(columnDefinition = "float not null default 0")
    private double nomineePercentage;

    /** NPS amount per month deducted from salary. */
    @Column(columnDefinition = "float not null default 0")
    private double monthlyContribution;

    /** Day the monthly contributions start, normally the first salary month. */
    private LocalDate contributionStartDate;

    /** XIRR % entered by the client, used for the projection and shown on the report. */
    @Column(columnDefinition = "float not null default 0")
    private double xirrPercent;

    private String notes;
}
