package com.artech.portfolio.mf;

import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.client.repository.ClientRepository;
import com.artech.portfolio.mf.entity.MfFolioScheme;
import com.artech.portfolio.mf.entity.MfFolioSchemeValuation;
import com.artech.portfolio.mf.entity.MfImportBatch;
import com.artech.portfolio.mf.entity.MfPortfolioSummary;
import com.artech.portfolio.mf.parser.KfCasParser;
import com.artech.portfolio.mf.repository.MfAmcRepository;
import com.artech.portfolio.mf.repository.MfFolioRepository;
import com.artech.portfolio.mf.repository.MfFolioSchemeNomineeRepository;
import com.artech.portfolio.mf.repository.MfFolioSchemeRepository;
import com.artech.portfolio.mf.repository.MfFolioSchemeTransactionRepository;
import com.artech.portfolio.mf.repository.MfFolioSchemeValuationRepository;
import com.artech.portfolio.mf.repository.MfImportBatchRepository;
import com.artech.portfolio.mf.repository.MfPortfolioSummaryRepository;
import com.artech.portfolio.mf.repository.tmp.MfTmpFolioRepository;
import com.artech.portfolio.mf.repository.tmp.MfTmpNomineeRepository;
import com.artech.portfolio.mf.repository.tmp.MfTmpPortfolioSummaryRepository;
import com.artech.portfolio.mf.repository.tmp.MfTmpSchemeRepository;
import com.artech.portfolio.mf.repository.tmp.MfTmpTransactionRepository;
import com.artech.portfolio.mf.repository.tmp.MfTmpValuationRepository;
import com.artech.portfolio.mf.service.MfImportService;
import com.artech.portfolio.mf.service.MfReconciliationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End to end check of the KFINTECH upload of MF.md 1-3 / 9 / 10 / 12 / 13
 * against the statement supplied with the specification: read the report, stage
 * it, reconcile it against the accepted data and accept it.
 *
 * <p>The datasource is a throw away sqlite file under target/, so neither the
 * developer's database nor another test is touched.</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:target/mf-import-flow.db",
        "spring.datasource.driver-class-name=org.sqlite.JDBC",
        // the context must start without a mail server (see application.yaml)
        "spring.mail.host=localhost",
        "spring.mail.username=test",
        "spring.mail.password=test"
})
class MfImportFlowTest {

    private static final Path REPORT = Path.of("102735162510202607363428594863322076.pdf");
    /** MF_V3 2 - the statement whose period the subset below sits inside. */
    private static final Path SUPERSET = Path.of("consolidated_account_stmt_01-09-01-25-10-26.pdf");
    /** MF_V3 2 - 14-May-2025 to 23-Oct-2025, entirely inside the superset. */
    private static final Path SUBSET = Path.of("consolidated_account_stmt_14-05-25-23-10-25.pdf");
    /** MF_R_V1 1/4 - three statements of the same portfolio with different periods. */
    private static final Path NEWEST = Path.of("01Oct2025Til02Dec2026.pdf");
    private static final Path OLDEST = Path.of("1stJan2022To31stDec2024.pdf");
    private static final Path MIDDLE = Path.of("1stOct2024Till30thSept2025.pdf");
    private static final String PASSWORD = "Anmol$09";
    /** Password of the three MF_R_V1 sample statements. */
    private static final String SAMPLE_PASSWORD = "Ratan$09";

    /**
     * MF_V3 4 - a statement may only be uploaded by the client whose PAN it
     * carries, so the owner of this test is the PAN printed on the sample
     * statement. The datasource is a throw away sqlite file under target/ and
     * is recreated for every run, so no earlier state can leak into the first
     * import each test asserts on.
     */
    private static final String OWNER = "AIGPR6090R";

    static {
        for (String suffix : new String[]{"", "-wal", "-shm"}) {
            try {
                Files.deleteIfExists(Path.of("target/mf-import-flow.db" + suffix));
            } catch (Exception ignored) {
                // a leftover file of an earlier run that cannot be removed is
                // cleared per test instead (see clearOwnersData)
            }
        }
    }

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private MfImportService importService;

    private Long ownerId;

    @Autowired
    private MfReconciliationService reconciliationService;

    @Autowired
    private MfImportBatchRepository batchRepository;

    @Autowired
    private MfTmpFolioRepository tmpFolioRepository;

    @Autowired
    private MfTmpSchemeRepository tmpSchemeRepository;

    @Autowired
    private MfTmpTransactionRepository tmpTransactionRepository;

    @Autowired
    private MfTmpValuationRepository tmpValuationRepository;

    @Autowired
    private MfTmpNomineeRepository tmpNomineeRepository;

    @Autowired
    private MfTmpPortfolioSummaryRepository tmpSummaryRepository;

    @Autowired
    private MfAmcRepository amcRepository;

    @Autowired
    private MfFolioRepository folioRepository;

    @Autowired
    private MfFolioSchemeRepository schemeRepository;

    @Autowired
    private MfFolioSchemeTransactionRepository transactionRepository;

    @Autowired
    private MfFolioSchemeValuationRepository valuationRepository;

    @Autowired
    private MfFolioSchemeNomineeRepository nomineeRepository;

    @Autowired
    private MfPortfolioSummaryRepository summaryRepository;

    /**
     * Every test starts from an empty portfolio for {@link #OWNER}, so a first
     * import really is the first one whatever ran before it.
     */
    @BeforeEach
    void clearOwnersData() {
        ownerId = clientRepository.findByPanIgnoreCase(OWNER).stream().findFirst()
                .map(Client::getId)
                .orElseGet(() -> {
                    Client c = new Client();
                    c.setPan(OWNER);
                    c.setName("Import Flow Owner");
                    return clientRepository.save(c).getId();
                });
        batchRepository.deleteAll(batchRepository.findByClientIdOrderByUploadedAtDesc(ownerId));
        tmpTransactionRepository.deleteByClientId(ownerId);
        tmpValuationRepository.deleteByClientId(ownerId);
        tmpNomineeRepository.deleteByClientId(ownerId);
        tmpSchemeRepository.deleteByClientId(ownerId);
        tmpFolioRepository.deleteByClientId(ownerId);
        tmpSummaryRepository.deleteByClientId(ownerId);
        transactionRepository.deleteByClientId(ownerId);
        valuationRepository.deleteByClientId(ownerId);
        nomineeRepository.deleteByClientId(ownerId);
        schemeRepository.deleteByClientId(ownerId);
        folioRepository.deleteByClientId(ownerId);
        summaryRepository.deleteByClientId(ownerId);
    }

    // ------------------------------------------------------------- passwords

    @Test
    void protectedReportAsksForAPassword() throws Exception {
        byte[] pdf = Files.readAllBytes(REPORT);
        KfCasParser parser = new KfCasParser();

        KfCasParser.PasswordRequiredException missing = assertThrows(
                KfCasParser.PasswordRequiredException.class, () -> parser.parse(pdf, null));
        assertTrue(missing.getMessage().contains("password protected"), missing.getMessage());

        KfCasParser.PasswordRequiredException blank = assertThrows(
                KfCasParser.PasswordRequiredException.class, () -> parser.parse(pdf, "  "));
        assertFalse(blank.getMessage().isBlank());

        assertThrows(KfCasParser.PasswordMismatchException.class, () -> parser.parse(pdf, "wrong"));
        assertNotNull(parser.parse(pdf, PASSWORD));
    }

    // ------------------------------------------------------------------ flow

    @Test
    void uploadReconcileAndAccept() throws Exception {
        byte[] pdf = Files.readAllBytes(REPORT);

        // 1 - a first upload stages the report exactly as it is printed
        Map<String, Object> first = importService.importFile(OWNER, REPORT.getFileName().toString(), pdf, PASSWORD);
        MfImportBatch batch = (MfImportBatch) first.get("batch");
        assertTrue(Boolean.TRUE.equals(first.get("firstImport")));
        assertTrue(batch.getTxnCount() > 2000, "every ledger row is staged: " + batch.getTxnCount());
        assertEquals(0, batch.getAdjustedCount(), "no threshold or ADJUSTED row is booked any more");
        assertTrue(batch.getFolioCount() > 0 && batch.getSchemeCount() > 0);
        // MF_V2 1 - the period shown is the one printed in the page header
        assertEquals(LocalDate.of(2007, 1, 25), batch.getReportFrom(),
                "the period starts where the statement prints it");
        assertEquals(LocalDate.of(2026, 10, 25), batch.getReportTo());
        assertFalse(tmpFolioRepository.findByClientIdOrderByFolioNo(ownerId).isEmpty());
        assertFalse(tmpTransactionRepository.findByClientId(ownerId).isEmpty());
        assertTrue(tmpTransactionRepository.findByClientId(ownerId).stream()
                .noneMatch(t -> "ADJUSTED".equals(t.getType())), "no adjusted row is staged");
        assertTrue(tmpTransactionRepository.findByClientId(ownerId).stream()
                .allMatch(t -> t.getTxnDate() != null), "every staged row carries a date");

        // 2 - the four reconciliation reports of MF_R_V2
        Map<String, Object> report = reconciliationService.report(batch.getId(), ownerId);
        assertNotNull(report.get("status"));
        assertFalse(Boolean.TRUE.equals(report.get("hasAcceptedData")), "nothing is accepted yet");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> reports = (List<Map<String, Object>>) report.get("reports");
        assertEquals(4, reports.size(),
                "AMC, new schemes, new transactions, valuation updates (MF_R_V2 14)");
        for (Map<String, Object> one : reports) {
            assertNotNull(one.get("rows"), "report " + one.get("id") + " carries rows");
            assertNotNull(one.get("status"), "report " + one.get("id") + " carries a colour code");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> counts = (Map<String, Object>) report.get("counts");
        assertEquals(tmpTransactionRepository.findByClientId(ownerId).size(),
                counts.get("newTransactions"), "every row of a first import is new");
        assertFalse(counts.containsKey("missingTransactions"),
                "the missing / out of sequence report is gone (MF_R_V2 3)");

        // MF_V2 2/4 - reports 1 and 4 carry the AMC of every row, and the
        // scheme column holds "folio number | scheme name", so the screen can
        // filter on date / folio # / scheme / AMC.
        List<Map<String, Object>> newTxns = rowsOf(reports, 3);
        assertFalse(newTxns.isEmpty(), "a first import brings new transactions");
        assertTrue(newTxns.stream().allMatch(r -> r.get("amc") != null),
                "every new transaction carries its folio's AMC");
        assertTrue(newTxns.stream().allMatch(r -> String.valueOf(r.get("scheme")).contains(" | ")),
                "the scheme column carries folio and scheme name");
        // MF_R_V2 2 - the new schemes are the first section of the report
        assertFalse(rowsOf(reports, 2).isEmpty(), "a first import brings new schemes");
        // MF_R_V2 14 - the AMC section is the first one, then the schemes
        assertEquals("AMC", String.valueOf(reports.get(0).get("name")),
                "the AMC section comes first: " + reports.get(0).get("name"));
        assertTrue(reports.get(1).get("name").toString().startsWith("New schemes"),
                "the new schemes are reported second: " + reports.get(1).get("name"));
        List<Map<String, Object>> valuations = rowsOf(reports, 4);
        assertFalse(valuations.isEmpty(), "a first import brings the scheme valuations");
        assertTrue(valuations.stream().allMatch(r -> r.get("amc") != null),
                "every valuation row carries its folio's AMC");

        // 3 - accepting copies the staged report into the permanent tables
        Map<String, Object> accepted = importService.accept(batch.getId(), ownerId);
        assertEquals("ACCEPTED", ((MfImportBatch) accepted.get("batch")).getStatus());
        assertFalse(folioRepository.findByClientIdOrderByFolioNo(ownerId).isEmpty());
        assertTrue(folioRepository.findByClientIdOrderByFolioNo(ownerId).stream()
                .allMatch(folio -> folio.getAmcId() != null
                        && "DETAIL_STATEMENT".equals(folio.getRefreshFrom())),
                "accepted detail folios reference normalized AMC and record their refresh source");
        assertTrue(amcRepository.count() > 0, "detail import populates the normalized AMC table");
        assertFalse(schemeRepository.findByClientId(ownerId).isEmpty());
        assertTrue(schemeRepository.findByClientId(ownerId).stream()
                .allMatch(scheme -> scheme.getFolioReference() != null
                        && scheme.getFolioReference().getAmcId() != null
                        && "DETAIL_STATEMENT".equals(scheme.getRefreshFrom())),
                "accepted detail schemes resolve their AMC through their parent folio and record refresh source");
        assertFalse(transactionRepository.findByClientId(ownerId).isEmpty());
        assertTrue(summaryRepository.findByClientIdOrderByAmc(ownerId).stream()
                .filter(row -> !row.isTotal())
                .allMatch(row -> row.getAmcId() != null
                        && "DETAIL_STATEMENT".equals(row.getRefreshFrom())
                        && "DETAIL_STATEMENT".equals(row.getMatchCondition())),
                "detail summaries carry AMC ID and source condition");
        assertEquals(batch.getTxnCount(), transactionRepository.findByClientId(ownerId).size(),
                "accepted rows equal the staged rows");

        // 4 - the same report again: nothing new, nothing missing, unchanged adjustments
        Map<String, Object> second = importService.importFile(OWNER, REPORT.getFileName().toString(), pdf, PASSWORD);
        assertFalse(Boolean.TRUE.equals(second.get("firstImport")), "the data is already accepted");
        MfImportBatch secondBatch = (MfImportBatch) second.get("batch");
        assertEquals(0, secondBatch.getAdjustedCount(), "no ADJUSTED row is ever booked");

        Map<String, Object> again = reconciliationService.report(secondBatch.getId(), ownerId);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> againReports = (List<Map<String, Object>>) again.get("reports");
        assertEquals(0, rowCount(againReports, 2), "no scheme is new");
        assertEquals(0, rowCount(againReports, 3), "the same report brings no new transaction");
        assertEquals(0, rowCount(againReports, 4), "the valuation dates are unchanged");
        assertEquals("GREEN", again.get("status"),
                "re-reading the accepted statement reconciles cleanly: " + again.get("counts"));

        // The duplicate upload is green with no deltas. Discarding it clears
        // staging; the reconciliation endpoint must not then call every
        // accepted ledger row "missing" (MF_V4 1).
        Map<String, Object> cleanBeforeDiscard = reconciliationService.report(secondBatch.getId(), ownerId);
        assertEquals("GREEN", cleanBeforeDiscard.get("status"));
        importService.discard(secondBatch.getId(), ownerId);
        Map<String, Object> cleanAfterDiscard = reconciliationService.report(secondBatch.getId(), ownerId);
        assertEquals("GREEN", cleanAfterDiscard.get("status"));
        @SuppressWarnings("unchecked")
        Map<String, Object> discardedCounts = (Map<String, Object>) cleanAfterDiscard.get("counts");
        for (String key : List.of("newSchemes", "newTransactions", "valuationUpdates")) {
            assertEquals(0, ((Number) discardedCounts.get(key)).intValue(), key);
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> discardedReports = (List<Map<String, Object>>) cleanAfterDiscard.get("reports");
        assertEquals(4, discardedReports.size());
        assertTrue(discardedReports.stream().allMatch(one -> "green".equals(one.get("status"))
                        && ((List<?>) one.get("rows")).isEmpty()),
                "a discarded upload has no reconciliation rows");

        // the import history keeps both uploads (MF.md 17)
        assertEquals(2, importService.listBatches(ownerId).size());
        assertNotNull(importService.parsedJson(secondBatch.getId(), ownerId));
    }

    // --------------------------------------------------------- MF_R_V2 10/11

    /**
     * The AMC section comes first, lists every company to reconcile and, when
     * one is selected, narrows the schemes, transactions and valuations to it;
     * selecting a scheme then narrows the transactions to that scheme.
     */
    @Test
    void amcSectionComesFirstAndNarrowsTheReportsBelowIt() throws Exception {
        MfImportBatch batch = (MfImportBatch) importFile(OWNER, REPORT).get("batch");
        List<Map<String, Object>> reports = reportsOf(reconciliationService.report(batch.getId(), ownerId));
        assertEquals(4, reports.size(), "AMC, new schemes, new transactions, valuation updates");
        assertEquals("AMC", reports.get(0).get("name"), "the AMC section is the first one");

        List<Map<String, Object>> amcs = rowsOf(reports, 1);
        assertFalse(amcs.isEmpty(), "the AMC section lists the companies to reconcile");
        for (Map<String, Object> row : amcs) {
            assertNotNull(row.get("amc"));
            assertTrue(((Number) row.get("schemes")).intValue() > 0,
                    "every listed AMC carries its schemes: " + row);
        }

        String amc = String.valueOf(amcs.get(0).get("amc"));
        List<Map<String, Object>> oneAmc = reportsOf(
                reconciliationService.report(batch.getId(), ownerId, amc, null));
        assertFalse(oneAmc.get(0).get("rows") == null, "the AMC report stays readable");
        List<Map<String, Object>> narrowedSchemes = rowsOf(oneAmc, 2);
        assertFalse(narrowedSchemes.isEmpty(), "the selected AMC keeps its new schemes");
        assertTrue(narrowedSchemes.stream().allMatch(r -> amc.equals(r.get("amc"))),
                "only the selected AMC's schemes are shown");
        assertTrue(rowsOf(oneAmc, 3).stream().allMatch(r -> amc.equals(r.get("amc"))),
                "only the selected AMC's transactions are shown");

        String scheme = String.valueOf(narrowedSchemes.get(0).get("scheme"));
        List<Map<String, Object>> oneScheme = reportsOf(
                reconciliationService.report(batch.getId(), ownerId, amc, scheme));
        List<Map<String, Object>> transactions = rowsOf(oneScheme, 3);
        assertFalse(transactions.isEmpty(), "the selected scheme keeps its transactions");
        assertTrue(transactions.stream().allMatch(r -> scheme.equals(r.get("scheme"))
                        && amc.equals(r.get("amc"))),
                "only the selected scheme's transactions are shown");
        assertTrue(rowsOf(oneScheme, 4).stream().allMatch(r -> scheme.equals(r.get("scheme"))),
                "only the selected scheme's valuation is shown");
    }

    // -------------------------------------------------------------- MF_V3 4

    @Test
    void anotherClientsStatementIsRejected() {
        RuntimeException error = assertThrows(RuntimeException.class,
                () -> importService.importFile("ZZZZZ9999Z", REPORT.getFileName().toString(),
                        readAllBytes(), PASSWORD));
        assertTrue(error.getMessage().contains("belongs to PAN"), error.getMessage());
        assertTrue(error.getMessage().contains("AIGPR6090R"), error.getMessage());
        // the check runs before anything is written, so no staging happened
        assertTrue(batchRepository.findByClientIdOrderByUploadedAtDesc(ownerId).isEmpty());
    }

    private static byte[] readAllBytes() {
        try {
            return Files.readAllBytes(REPORT);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void panMatchingIgnoresTheCaseTheStatementPrintsItIn() throws Exception {
        Map<String, Object> upload = importFile("aigpr6090r", REPORT);
        assertNotNull(upload.get("batch"));
    }

    // -------------------------------------------------------------- MF_V3 2

    /**
     * A statement whose period sits inside an accepted one adds nothing: every
     * report is green and empty, and accepting it changes no table at all
     * (MF_V3 2/3). The statement printed an accepted transaction the data on
     * file has lost - the one case that must still turn red - is checked at
     * the end.
     */
    @Test
    void subsetStatementReconcilesCleanAgainstTheAcceptedSuperset() throws Exception {
        Map<String, Object> first = importFile(OWNER, SUPERSET);
        MfImportBatch superset = (MfImportBatch) first.get("batch");
        assertEquals(LocalDate.of(2001, 9, 1), superset.getReportFrom());
        assertEquals(LocalDate.of(2026, 10, 25), superset.getReportTo());
        importService.accept(superset.getId(), ownerId);
        long acceptedTxns = transactionRepository.findByClientId(ownerId).size();
        long acceptedSchemes = schemeRepository.findByClientId(ownerId).size();
        long acceptedSummaryRows = summaryRepository.findByClientIdOrderByAmc(ownerId).size();

        Map<String, Object> second = importFile(OWNER, SUBSET);
        MfImportBatch subset = (MfImportBatch) second.get("batch");
        assertEquals(LocalDate.of(2025, 5, 14), subset.getReportFrom());
        assertEquals(LocalDate.of(2025, 10, 23), subset.getReportTo());
        assertFalse(Boolean.TRUE.equals(second.get("firstImport")), "the data is already accepted");

        Map<String, Object> report = reconciliationService.report(subset.getId(), ownerId);
        assertEquals(Boolean.FALSE, report.get("summaryWillUpdate"),
                "an older statement cannot refresh the summary: " + report.get("note"));
        assertEquals("GREEN", report.get("status"),
                "a subset of the accepted statement reconciles clean: " + report.get("counts"));
        @SuppressWarnings("unchecked")
        Map<String, Object> counts = (Map<String, Object>) report.get("counts");
        for (String key : List.of("newSchemes", "newTransactions", "valuationUpdates")) {
            assertEquals(0, ((Number) counts.get(key)).intValue(), key);
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> reports = (List<Map<String, Object>>) report.get("reports");
        assertEquals(4, reports.size());
        for (Map<String, Object> one : reports) {
            assertEquals(0, ((List<?>) one.get("rows")).size(),
                    "report " + one.get("id") + " carries no record");
        }

        // accepting it writes nothing and leaves the summary alone (MF_V3 6)
        Map<String, Object> accepted = importService.accept(subset.getId(), ownerId);
        assertEquals(Boolean.FALSE, accepted.get("summaryUpdated"),
                "an older statement may not move the summary");
        assertEquals(acceptedTxns, transactionRepository.findByClientId(ownerId).size());
        assertEquals(acceptedSchemes, schemeRepository.findByClientId(ownerId).size());
        assertTrue(summaryRepository.findByClientIdOrderByAmc(ownerId).size() > 0);
        assertTrue(summaryRepository.findByClientIdOrderByAmc(ownerId).stream()
                .filter(row -> !row.isTotal())
                .allMatch(row -> "DETAIL_STATEMENT".equals(row.getRefreshFrom())
                        && "DETAIL_STATEMENT".equals(row.getMatchCondition())),
                "MF_V5 refreshes the snapshot and marks it as sourced from the accepted detail report");
    }

    // -------------------------------------------------------------- utilities

    private Map<String, Object> importFile(String owner, Path statement) throws Exception {
        return importService.importFile(owner, statement.getFileName().toString(),
                Files.readAllBytes(statement), PASSWORD);
    }

    /** The MF_R_V2 samples (`01Oct2025Til02Dec2026.pdf` and the older two) use this password. */
    private Map<String, Object> importSample(String owner, Path statement) throws Exception {
        return importService.importFile(owner, statement.getFileName().toString(),
                Files.readAllBytes(statement), SAMPLE_PASSWORD);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> reportsOf(Map<String, Object> report) {
        return (List<Map<String, Object>>) report.get("reports");
    }

    @SuppressWarnings("unchecked")
    private static long rowCount(List<Map<String, Object>> reports, int reportId) {
        return rowsOf(reports, reportId).size();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> rowsOf(List<Map<String, Object>> reports, int reportId) {
        return reports.stream()
                .filter(r -> Integer.valueOf(reportId).equals(r.get("id")))
                .findFirst()
                .map(r -> (List<Map<String, Object>>) r.get("rows"))
                .orElse(List.of());
    }

    // --------------------------------------------------------- MF_R_V2 4/5

    /**
     * The summary always holds the report whose period ends closest to today and
     * a scheme keeps the most recent value date: an older upload that arrives
     * later only adds the transactions and schemes it is missing.
     */
    @Test
    void olderStatementKeepsSummaryAndValuationOfTheNewestOne() throws Exception {
        MfImportBatch newest = (MfImportBatch) importSample(OWNER, NEWEST).get("batch");
        assertEquals(LocalDate.of(2026, 12, 2), newest.getReportTo());
        importService.accept(newest.getId(), ownerId);
        Map<String, BigDecimal> summary = summarySnapshot();
        Map<Long, LocalDate> valueDates = valuationDates();
        int acceptedTxns = transactionRepository.findByClientId(ownerId).size();
        assertFalse(summary.isEmpty(), "the newest statement fills mf_portfolio_summary");
        assertFalse(valueDates.isEmpty(), "the newest statement fills the valuations");

        MfImportBatch oldest = (MfImportBatch) importSample(OWNER, OLDEST).get("batch");
        assertEquals(LocalDate.of(2024, 12, 31), oldest.getReportTo());
        Map<String, Object> report = reconciliationService.report(oldest.getId(), ownerId);
        assertEquals(Boolean.FALSE, report.get("summaryWillUpdate"),
                "an accepted statement ends later than this upload");
        @SuppressWarnings("unchecked")
        Map<String, Object> counts = (Map<String, Object>) report.get("counts");
        assertTrue(((Number) counts.get("newTransactions")).intValue() > 0,
                "the older period brings transactions the newest one does not carry");
        // MF_R_V1 4 - a scheme whose 2018 valuation is on file may move forward
        // to this longer period's 2024 value date, but never back in time.
        for (Map<String, Object> row : rowsOf(reportsOf(report), 4)) {
            String previous = String.valueOf(row.get("previousDate"));
            String next = String.valueOf(row.get("newDate"));
            if (!previous.isEmpty() && !next.isEmpty()) {
                assertTrue(next.compareTo(previous) >= 0,
                        "valuation moved back from " + previous + " to " + next);
            }
        }

        Map<String, Object> accepted = importService.accept(oldest.getId(), ownerId);
        assertEquals(Boolean.FALSE, accepted.get("summaryUpdated"));
        assertTrue(transactionRepository.findByClientId(ownerId).size() > acceptedTxns,
                "the new transactions of the older period are captured");
        assertSameSummary(summary, "mf_portfolio_summary keeps the newest statement's figures");
        assertNoValuationMovedBack(valueDates);

        MfImportBatch middle = (MfImportBatch) importSample(OWNER, MIDDLE).get("batch");
        assertEquals(LocalDate.of(2025, 9, 30), middle.getReportTo());
        Map<String, Object> middleReport = reconciliationService.report(middle.getId(), ownerId);
        assertEquals(Boolean.FALSE, middleReport.get("summaryWillUpdate"));
        importService.accept(middle.getId(), ownerId);
        assertSameSummary(summary, "a statement ending in 2025 still cannot move the 2026 summary");
        assertNoValuationMovedBack(valueDates);
    }

    /** MF_R_V1 1 - the summary must still hold the same rows and the same money. */
    private void assertSameSummary(Map<String, BigDecimal> before, String message) {
        Map<String, BigDecimal> after = summarySnapshot();
        assertEquals(before.keySet(), after.keySet(), message);
        for (Map.Entry<String, BigDecimal> entry : before.entrySet()) {
            BigDecimal now = after.get(entry.getKey());
            assertTrue(now != null && (entry.getValue() == null ? now == null
                            : entry.getValue().compareTo(now) == 0),
                    message + " (row " + entry.getKey() + ")");
        }
    }

    /** Market value of every summary row, keyed by AMC (0 for the total row). */
    private Map<String, BigDecimal> summarySnapshot() {
        Map<String, BigDecimal> rows = new LinkedHashMap<>();
        for (MfPortfolioSummary row : summaryRepository.findByClientIdOrderByAmc(ownerId)) {
            rows.put(row.isTotal() ? "TOTAL" : String.valueOf(row.getAmcId()), row.getMarketValue());
        }
        return rows;
    }

    /** Value date of every accepted scheme valuation, keyed by scheme id. */
    private Map<Long, LocalDate> valuationDates() {
        Map<Long, LocalDate> dates = new LinkedHashMap<>();
        List<Long> schemeIds = schemeRepository.findByClientId(ownerId).stream()
                .map(MfFolioScheme::getId).toList();
        if (schemeIds.isEmpty()) {
            return dates;
        }
        for (MfFolioSchemeValuation value : valuationRepository.findBySchemeIdIn(schemeIds)) {
            dates.put(value.getSchemeId(), value.getValueDate());
        }
        return dates;
    }

    /** MF_R_V1 4 - no later import may move a value date back in time. */
    private void assertNoValuationMovedBack(Map<Long, LocalDate> before) {
        Map<Long, LocalDate> after = valuationDates();
        assertFalse(after.isEmpty(), "the valuations are still on file");
        for (Map.Entry<Long, LocalDate> entry : after.entrySet()) {
            LocalDate was = before.get(entry.getKey());
            if (was == null || entry.getValue() == null) {
                continue;
            }
            assertFalse(entry.getValue().isBefore(was),
                    "valuation of scheme " + entry.getKey() + " moved back from " + was
                            + " to " + entry.getValue());
        }
    }
}
