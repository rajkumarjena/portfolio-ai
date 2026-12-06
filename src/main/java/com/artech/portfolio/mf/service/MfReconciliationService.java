package com.artech.portfolio.mf.service;

import java.util.Map;

/**
 * What an accept would change, read from the uploaded temporary tables
 * against the accepted data. There is no threshold: every row is compared as
 * printed and only the new records are reported, in this order (MF_R_V2 14):
 *
 * <ol>
 *   <li>1 - AMC: every AMC whose schemes, transactions or valuations still
 *          have something to reconcile (MF_R_V2 10);</li>
 *   <li>2 - new schemes in this upload, schemes the accepted data does not
 *          have;</li>
 *   <li>3 - new transactions in this upload, ledger rows absent from the
 *          permanent tables;</li>
 *   <li>4 - scheme valuation updates, the most recent value date of every
 *          scheme - or every valuation of the upload whose period ends
 *          closest to today (MF_R_V2 5).</li>
 * </ol>
 *
 * <p>Selecting an AMC narrows the schemes, transactions and valuations to
 * that AMC; selecting a scheme then narrows the transactions and the
 * valuations to that scheme (MF_R_V2 10/11). The scheme and AMC filters of
 * the two lower tables were removed (MF_R_V2 12/13). The missing / out of
 * sequence report was removed with its comparison logic (MF_R_V2 3).</p>
 */
public interface MfReconciliationService {

    /** The whole report: every AMC and every record behind it. */
    Map<String, Object> report(Long batchId, String ownerPan);

    /**
     * The report narrowed to one AMC, and under it one scheme. A null or
     * blank selection means everything (MF_R_V2 10/11).
     */
    Map<String, Object> report(Long batchId, String ownerPan, String amc, String scheme);
}
