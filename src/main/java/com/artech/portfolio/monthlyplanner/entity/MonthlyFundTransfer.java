package com.artech.portfolio.monthlyplanner.entity;

import com.artech.portfolio.client.entity.Client;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;

/**
 * MP_V7 - one Fund Transfer sent from the signed-in client to another registered
 * client. The transfer is shown as a read-only Miscellaneous row in the sender's
 * Spending and in the receiver's Earnings, so neither side types it twice.
 *
 * <p>The amount is the figure of one occurrence; a repeating transfer is counted
 * in every month its frequency falls on, exactly like a planner entry.</p>
 */
@Entity
@Table(name = "monthly_fund_transfer")
@Data
public class MonthlyFundTransfer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The sender - always the signed-in client. */
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Client client;

    /** The receiver's client id; a transfer to a client that is later removed keeps its name. */
    @Column(name = "payee_client_id")
    private Long payeeClientId;

    private String payeeName;

    /** True when the receiver is one of the sender's family members (MP_V7 #4). */
    private boolean family;

    private double amount;

    @Column(name = "transfer_date")
    private LocalDate transferDate;

    private boolean recurring;

    private String frequency;

    private String note;
}
