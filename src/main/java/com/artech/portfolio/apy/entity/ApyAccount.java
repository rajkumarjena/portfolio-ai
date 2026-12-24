package com.artech.portfolio.apy.entity;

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
 * APY-NPS.md 1, 4: the Atal Pension Yojana account header copied from the APY
 * transaction statement (PRAN, registration date, nominee, APY-SP bank) plus
 * the contribution plan (amount, periodicity, start date) and the interest
 * rate used to value the contributions as of today.
 *
 * <p>One APY account per client. The owner is always bound from the session.</p>
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = "client_id"))
@Data
public class ApyAccount {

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

    /** Permanent Retirement Account Number printed on the statement. */
    private String pran;

    /** Registration Date printed on the statement, for example 10-Feb-2017. */
    private LocalDate registrationDate;

    private LocalDate dateOfBirth;

    /** IRA Status, for example IRA compliant. */
    private String iraStatus;

    private String nomineeName;
    private double nomineePercentage;
    private String mobile;
    private String email;

    /** Id of the client bank account linked to this APY account, if picked. */
    private Long bankAccountId;
    /** Bank name copied from the picked client bank account. */
    private String bankName;

    /** Saving Bank A/C No printed on the statement. */
    private String savingBankAccountNumber;

    /** APY-SP Bank Name, for example IDBI BANK LTD. */
    private String apyBankName;
    /** APY-SP Bank Reg. no / collection account, for example 7001945. */
    private String apyBankAccountNumber;
    /** APY-SP Bank Branch Name, for example IDBI Bank MUMBAI -CHEMBUR. */
    private String apyBankBranch;
    /** APY-SP Bank Branch Address. */
    private String apyBankBranchAddress;
    /** APY-SP Bank Branch Reg No, for example NPS205627G. */
    private String apySpRegNo;

    // SQLite refuses to ADD a NOT NULL column without a default.
    /** Pension Amount Selected (guaranteed monthly pension), for example 5000. */
    @Column(columnDefinition = "float not null default 0")
    private double pensionAmount;

    /** Contribution paid each period, for example 7778. */
    @Column(columnDefinition = "float not null default 0")
    private double contributionAmount;

    /** MONTHLY, HALF_YEARLY or YEARLY. */
    private String periodicity;

    /** Interest % used to value the contributions as of today. */
    @Column(columnDefinition = "float not null default 0")
    private double interestRate;

    /** Day of the first contribution; later contributions repeat every period. */
    private LocalDate contributionStartDate;

    private String notes;
}
