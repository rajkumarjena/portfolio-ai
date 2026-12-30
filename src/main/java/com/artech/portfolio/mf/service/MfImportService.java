package com.artech.portfolio.mf.service;

import com.artech.portfolio.mf.entity.MfImportBatch;

import java.util.List;
import java.util.Map;

/**
 * KFINTECH CAS upload flow (MF.md 1-3, 9, 16, 17):
 * <pre>
 *   upload (pdf + password) -> parsed into the TEMPORARY table set
 *   reconciliation report    -> read back from temp against the accepted data
 *   accept                   -> temp copied into the PERMANENT table set
 * </pre>
 * Nothing is written before the pdf has been read successfully, so a failed
 * upload leaves the last good staging data in the temporary tables (MF.md 9).
 */
public interface MfImportService {

    /**
     * Parses the uploaded report and refreshes the temporary table set.
     *
     * @param pan      PAN of the client who owns the statement (login name);
     *                 the server resolves it to the client id
     * @param password password of the protected pdf, may be null when the file
     *                 is not encrypted (MF.md 2/3)
     */
    Map<String, Object> importFile(String pan, String fileName, byte[] data, String password);

    /** Import history of the client (MF.md 17). */
    List<MfImportBatch> listBatches(Long clientId);

    /** The parsed report as JSON, for the high level check (MF.md 16). */
    String parsedJson(Long batchId, Long clientId);

    /** Commits the reviewed temporary tables into the permanent ones (MF.md 12/13). */
    Map<String, Object> accept(Long batchId, Long clientId);

    /** Drops an upload that must not reach the permanent tables (MF.md 17). */
    void discard(Long batchId, Long clientId);
}
