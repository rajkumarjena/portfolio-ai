package com.artech.portfolio.mf.entity.tmp;

import com.artech.portfolio.mf.entity.base.MfTxnBase;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Temporary ledger row of the statement under reconciliation (MF.md 7g/9),
 * captured exactly as the statement prints it (MF_R_V1 2).
 */
@Entity
@Table(name = "mf_tmp_folio_scheme_transactions")
public class MfTmpTransaction extends MfTxnBase {
}
