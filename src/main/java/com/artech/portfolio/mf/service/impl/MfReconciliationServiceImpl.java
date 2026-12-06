package com.artech.portfolio.mf.service.impl;

import com.artech.portfolio.mf.entity.MfFolio;
import com.artech.portfolio.mf.entity.MfFolioScheme;
import com.artech.portfolio.mf.entity.MfFolioSchemeTransaction;
import com.artech.portfolio.mf.entity.MfFolioSchemeValuation;
import com.artech.portfolio.mf.entity.MfImportBatch;
import com.artech.portfolio.mf.entity.tmp.MfTmpFolio;
import com.artech.portfolio.mf.entity.tmp.MfTmpScheme;
import com.artech.portfolio.mf.entity.tmp.MfTmpTransaction;
import com.artech.portfolio.mf.entity.tmp.MfTmpValuation;
import com.artech.portfolio.mf.repository.MfFolioRepository;
import com.artech.portfolio.mf.repository.MfFolioSchemeRepository;
import com.artech.portfolio.mf.repository.MfFolioSchemeTransactionRepository;
import com.artech.portfolio.mf.repository.MfFolioSchemeValuationRepository;
import com.artech.portfolio.mf.repository.MfImportBatchRepository;
import com.artech.portfolio.mf.repository.tmp.MfTmpFolioRepository;
import com.artech.portfolio.mf.repository.tmp.MfTmpSchemeRepository;
import com.artech.portfolio.mf.repository.tmp.MfTmpTransactionRepository;
import com.artech.portfolio.mf.repository.tmp.MfTmpValuationRepository;
import com.artech.portfolio.mf.service.MfReconciliationService;
import com.artech.portfolio.mf.util.MfTxnIdentity;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * What an accept would change, read straight out of the two table sets - the
 * temporary upload against the accepted data (MF_R_V2).
 *
 * <p>There is no threshold and no tolerance: every row the statement prints is
 * captured exactly as printed, and a row is compared with the accepted tables
 * by its own identity (folio + scheme + date + type + description + numbers).
 * Only what the accepted data does not hold yet is staged for review, which is
 * the whole content of the temporary tables on the first screen load.</p>
 *
 * <ol>
 *   <li>1 - AMC: every AMC whose schemes, transactions or valuations still
 *          have something to reconcile (MF_R_V2 10);</li>
 *   <li>2 - New schemes in this upload: schemes the accepted data does not
 *          have (MF_R_V2 2);</li>
 *   <li>3 - New transactions in this upload: ledger rows the accepted data
 *          does not have (MF_R_V2 1);</li>
 *   <li>4 - Scheme valuation updates: a scheme keeps the most recent value
 *          date from all imports so far, or every valuation of the upload
 *          whose period ends closest to today (MF_R_V2 5).</li>
 * </ol>
 *
 * <p>Selecting an AMC narrows the schemes, transactions and valuations to
 * that AMC (MF_R_V2 10/11); selecting a scheme then narrows the
 * transactions and the valuations to that scheme (MF_R_V2 11). The scheme and
 * AMC filters of the two lower tables were removed with the browser side
 * filtering (MF_R_V2 12/13), so the narrowing happens here.</p>
 */
@Service
public class MfReconciliationServiceImpl implements MfReconciliationService {

    /** Report ids, in the order the page shows them (MF_R_V2 14). */
    private static final int REPORT_AMC = 1;
    private static final int REPORT_SCHEMES = 2;
    private static final int REPORT_TRANSACTIONS = 3;
    private static final int REPORT_VALUATIONS = 4;

    private final MfImportBatchRepository batchRepository;

    private final MfTmpFolioRepository tmpFolioRepository;
    private final MfTmpSchemeRepository tmpSchemeRepository;
    private final MfTmpValuationRepository tmpValuationRepository;
    private final MfTmpTransactionRepository tmpTransactionRepository;

    private final MfFolioRepository folioRepository;
    private final MfFolioSchemeRepository schemeRepository;
    private final MfFolioSchemeValuationRepository valuationRepository;
    private final MfFolioSchemeTransactionRepository transactionRepository;

    public MfReconciliationServiceImpl(MfImportBatchRepository batchRepository,
                                       MfTmpFolioRepository tmpFolioRepository,
                                       MfTmpSchemeRepository tmpSchemeRepository,
                                       MfTmpValuationRepository tmpValuationRepository,
                                       MfTmpTransactionRepository tmpTransactionRepository,
                                       MfFolioRepository folioRepository,
                                       MfFolioSchemeRepository schemeRepository,
                                       MfFolioSchemeValuationRepository valuationRepository,
                                       MfFolioSchemeTransactionRepository transactionRepository) {
        this.batchRepository = batchRepository;
        this.tmpFolioRepository = tmpFolioRepository;
        this.tmpSchemeRepository = tmpSchemeRepository;
        this.tmpValuationRepository = tmpValuationRepository;
        this.tmpTransactionRepository = tmpTransactionRepository;
        this.folioRepository = folioRepository;
        this.schemeRepository = schemeRepository;
        this.valuationRepository = valuationRepository;
        this.transactionRepository = transactionRepository;
    }

    @Override
    public Map<String, Object> report(Long batchId, String ownerPan) {
        return report(batchId, ownerPan, null, null);
    }

    /**
     * The whole report, narrowed to one AMC and, under it, one scheme
     * (MF_R_V2 10/11). A blank selection means "everything".
     */
    @Override
    public Map<String, Object> report(Long batchId, String ownerPan, String amc, String scheme) {
        MfImportBatch batch = batchRepository.findByIdAndPan(batchId, ownerPan).stream().findFirst()
                .orElseThrow(() -> new RuntimeException("Import " + batchId + " was not found for this client"));

        Snapshot accepted = loadPermanent(ownerPan);
        // MF_R_V2 4/5 - the upload whose period ends closest to today owns
        // the summary and shows every valuation it carries.
        boolean closestToToday = isClosestToToday(batch, ownerPan);
        Snapshot temp = loadTemporary(ownerPan);

        String amcFilter = blankToNull(amc);
        String schemeFilter = blankToNull(scheme);

        Map<String, Object> newSchemes = newSchemes(temp, accepted, amcFilter);
        Map<String, Object> newTransactions = newTransactions(temp, accepted, amcFilter, schemeFilter);
        Map<String, Object> valuationUpdates = valuationUpdates(temp, accepted, closestToToday,
                amcFilter, schemeFilter);
        Map<String, Object> amcSection = amcSection(newSchemes, newTransactions, valuationUpdates);

        return body(batch, accepted, closestToToday,
                List.of(amcSection, newSchemes, newTransactions, valuationUpdates),
                amcFilter, schemeFilter);
    }

    /** Assembles the response the reconciliation screen reads. */
    private Map<String, Object> body(MfImportBatch batch, Snapshot accepted,
                                     boolean closestToToday, List<Map<String, Object>> reports,
                                     String amcFilter, String schemeFilter) {
        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("amc", rows(reports.get(0)).size());
        counts.put("newSchemes", rows(reports.get(1)).size());
        counts.put("newTransactions", rows(reports.get(2)).size());
        counts.put("valuationUpdates", rows(reports.get(3)).size());

        Map<String, Object> selection = new LinkedHashMap<>();
        selection.put("amc", str(amcFilter));
        selection.put("scheme", str(schemeFilter));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("batch", batch);
        body.put("hasAcceptedData", !accepted.schemes.isEmpty());
        body.put("summaryWillUpdate", closestToToday);
        body.put("status", overallStatus(reports));
        body.put("counts", counts);
        body.put("selection", selection);
        body.put("reports", reports);
        body.put("note", summaryNote(accepted, closestToToday));
        return body;
    }

    private static String summaryNote(Snapshot accepted, boolean closestToToday) {
        if (accepted.schemes.isEmpty()) {
            return "Nothing is accepted yet, so accepting this upload fills the portfolio summary from it.";
        }
        return closestToToday
                ? "This upload ends on the date closest to today, so the portfolio summary is refreshed from it."
                : "An accepted report ends closer to today than this upload, so the portfolio summary is kept as it is.";
    }

    /**
     * MF_R_V2 4/5 - the report whose period ends closest to today owns the
     * summary and the valuations. This upload only wins when its end date is
     * at least as close to today as every accepted import.
     */
    private boolean isClosestToToday(MfImportBatch batch, String ownerPan) {
        LocalDate end = batch.getReportTo();
        if (end == null) {
            return false;
        }
        LocalDate today = LocalDate.now();
        long best = Math.abs(ChronoUnit.DAYS.between(end, today));
        for (MfImportBatch other : batchRepository.findByPanAndStatusOrderByUploadedAtDesc(ownerPan, "ACCEPTED")) {
            if (Objects.equals(other.getId(), batch.getId()) || other.getReportTo() == null) {
                continue;
            }
            if (Math.abs(ChronoUnit.DAYS.between(other.getReportTo(), today)) < best) {
                return false;                   // an accepted report ends closer to today
            }
        }
        return true;
    }

    // ------------------------------------------------------------ report 1

    /**
     * MF_R_V2 10 - the first section: every AMC whose schemes, transactions
     * or valuations are to be reconciled, with the count of each. The table
     * always lists every AMC of the upload so the client can switch; the
     * rows under it are narrowed by the AMC selection.
     */
    private static Map<String, Object> amcSection(Map<String, Object> schemes,
                                                  Map<String, Object> transactions,
                                                  Map<String, Object> valuations) {
        Map<String, Object> report = report(REPORT_AMC, "AMC");
        Map<String, int[]> counts = new TreeMap<>();
        countAmc(schemes, counts, 0);
        countAmc(transactions, counts, 1);
        countAmc(valuations, counts, 2);
        for (Map.Entry<String, int[]> entry : counts.entrySet()) {
            int[] numbers = entry.getValue();
            row(report, "green",
                    "amc", entry.getKey(),
                    "schemes", numbers[0],
                    "transactions", numbers[1],
                    "valuations", numbers[2]);
        }
        int count = rows(report).size();
        finish(report, "green", count == 0
                ? "No scheme of this upload is waiting to be reconciled"
                : count + " AMC(s) carry schemes, transactions or valuations to reconcile");
        return report;
    }

    private static void countAmc(Map<String, Object> report, Map<String, int[]> counts, int index) {
        for (Map<String, Object> row : rows(report)) {
            String amc = str(row.get("amc")).trim();
            if (amc.isEmpty()) {
                continue;
            }
            counts.computeIfAbsent(amc, key -> new int[3])[index]++;
        }
    }

    // ------------------------------------------------------------ report 2

    /** MF_R_V2 2 - the second section: schemes the accepted data does not have. */
    private Map<String, Object> newSchemes(Snapshot temp, Snapshot accepted, String amcFilter) {
        Map<String, Object> report = report(REPORT_SCHEMES, "New schemes in this upload");
        for (Scheme scheme : temp.schemes.values()) {
            if (accepted.schemes.containsKey(scheme.key)) {
                continue;
            }
            if (amcFilter != null && !amcFilter.equals(scheme.amc)) {
                continue;                       // narrowed to the selected AMC
            }
            row(report, "green",
                    "folio", scheme.folioNo,
                    "scheme", scheme.key,
                    "amc", scheme.amc,
                    "isin", scheme.isin,
                    "units", scheme.close);
        }
        int count = rows(report).size();
        finish(report, "green", count == 0
                ? "Every scheme of this upload is already on file"
                : count + " new scheme(s) will be added on accept");
        return report;
    }

    // ------------------------------------------------------------ report 3

    /**
     * MF_R_V2 1 - the third section: every row of the upload is validated
     * against the permanent tables and only the ones that are absent there are
     * listed; a row already on file is discarded. The rows are narrowed by the
     * selected AMC and, under it, the selected scheme (MF_R_V2 11).
     */
    private Map<String, Object> newTransactions(Snapshot temp, Snapshot accepted,
                                                String amcFilter, String schemeFilter) {
        Map<String, Object> report = report(REPORT_TRANSACTIONS, "New transactions in this upload");
        for (Txn txn : temp.transactions) {
            if (accepted.txnKeys.contains(txn.identity)) {
                continue;
            }
            if (amcFilter != null && !amcFilter.equals(txn.amc)) {
                continue;
            }
            if (schemeFilter != null && !schemeFilter.equals(txn.schemeKey)) {
                continue;
            }
            row(report, "green",
                    "scheme", txn.schemeKey,
                    "amc", txn.amc,
                    "date", str(txn.date),
                    "description", str(txn.description),
                    "amount", txn.amount,
                    "units", txn.units,
                    "type", str(txn.type));
        }
        int count = rows(report).size();
        finish(report, "green", count == 0
                ? "Every transaction of this upload is already on file"
                : count + " new transaction(s) will be added on accept");
        return report;
    }

    // ------------------------------------------------------------ report 4

    /**
     * MF_R_V2 5 - the valuation of every scheme keeps the most recent value
     * date from all imports so far. When this upload is the one whose period
     * ends closest to today, its whole valuation set is taken as it is; any
     * other upload may only add a valuation the accepted data does not have,
     * or a later value date than the one on file.
     */
    private Map<String, Object> valuationUpdates(Snapshot temp, Snapshot accepted,
                                                 boolean closestToToday,
                                                 String amcFilter, String schemeFilter) {
        Map<String, Object> report = report(REPORT_VALUATIONS, "Scheme valuation updates");
        for (Map.Entry<String, Valuation> entry : temp.values.entrySet()) {
            String key = entry.getKey();
            Valuation staged = entry.getValue();
            if (amcFilter != null && !amcFilter.equals(staged.amc)) {
                continue;
            }
            if (schemeFilter != null && !schemeFilter.equals(key)) {
                continue;
            }
            Valuation stored = accepted.values.get(key);
            String reason;
            if (stored == null) {
                reason = "The scheme is new, its valuation is added with the upload";
            } else if (closestToToday && !sameValuation(staged, stored)) {
                reason = "This upload ends closest to today, so its valuation is taken as it is";
            } else if (staged.valueDate == null) {
                continue;                       // a valuation without a date never wins
            } else if (stored.valueDate == null || staged.valueDate.isAfter(stored.valueDate)) {
                reason = "A later value date replaces the stored valuation";
            } else {
                continue;                       // the accepted valuation is the latest
            }
            row(report, "green",
                    "scheme", key,
                    "amc", staged.amc,
                    "previousDate", str(stored == null ? null : stored.valueDate),
                    "newDate", str(staged.valueDate),
                    "cost", staged.cost,
                    "market", staged.market,
                    "reason", reason);
        }
        int count = rows(report).size();
        finish(report, "green", count == 0
                ? "Every scheme already holds the most recent valuation"
                : count + " valuation(s) will be refreshed to their latest value date");
        return report;
    }

    /** True when the accepted valuation already carries exactly these figures. */
    private static boolean sameValuation(Valuation staged, Valuation stored) {
        return Objects.equals(staged.valueDate, stored.valueDate)
                && sameNumber(staged.cost, stored.cost)
                && sameNumber(staged.market, stored.market);
    }

    private static boolean sameNumber(BigDecimal left, BigDecimal right) {
        if (left == null || right == null) {
            return left == right;
        }
        return left.compareTo(right) == 0;
    }

    // -------------------------------------------------------------- loading

    private Snapshot loadTemporary(String ownerPan) {
        Snapshot snapshot = new Snapshot();
        Map<Long, MfTmpFolio> foliosById = new HashMap<>();
        for (MfTmpFolio folio : tmpFolioRepository.findByOwnerPanOrderByFolioNo(ownerPan)) {
            foliosById.put(folio.getId(), folio);
        }
        Map<Long, String> keyBySchemeId = new HashMap<>();
        for (MfTmpScheme scheme : tmpSchemeRepository.findByOwnerPan(ownerPan)) {
            MfTmpFolio folio = foliosById.get(scheme.getFolioId());
            String key = schemeKey(folio == null ? null : folio.getFolioNo(), scheme.getScheme());
            keyBySchemeId.put(scheme.getId(), key);
            snapshot.schemes.put(key, new Scheme(key,
                    folio == null ? null : folio.getFolioNo(),
                    folio == null ? "" : folio.getAmc(),
                    scheme.getIsin(), scheme.getOpenUnits(), scheme.getCloseUnits()));
        }
        for (MfTmpValuation value : tmpValuationRepository.findBySchemeIdIn(keyBySchemeId.keySet())) {
            String key = keyBySchemeId.get(value.getSchemeId());
            Scheme scheme = snapshot.schemes.get(key);
            snapshot.values.put(key, new Valuation(key,
                    scheme == null ? "" : scheme.amc,
                    value.getValueDate(), value.getCostValue(), value.getMarketValue()));
        }
        for (MfTmpTransaction row : tmpTransactionRepository.findBySchemeIdIn(keyBySchemeId.keySet())) {
            String key = keyBySchemeId.get(row.getSchemeId());
            snapshot.add(new Txn(key, row.getTxnDate(), row.getType(), row.getDescription(),
                    row.getAmount(), row.getUnits(), amcOf(snapshot, key)));
        }
        return snapshot;
    }

    private Snapshot loadPermanent(String ownerPan) {
        Snapshot snapshot = new Snapshot();
        Map<Long, MfFolio> foliosById = new HashMap<>();
        for (MfFolio folio : folioRepository.findByOwnerPanOrderByFolioNo(ownerPan)) {
            foliosById.put(folio.getId(), folio);
        }
        Map<Long, String> keyBySchemeId = new HashMap<>();
        for (MfFolioScheme scheme : schemeRepository.findByOwnerPan(ownerPan)) {
            MfFolio folio = foliosById.get(scheme.getFolioId());
            String key = schemeKey(folio == null ? null : folio.getFolioNo(), scheme.getScheme());
            keyBySchemeId.put(scheme.getId(), key);
            snapshot.schemes.put(key, new Scheme(key,
                    folio == null ? null : folio.getFolioNo(),
                    folio == null ? "" : folio.getAmc(),
                    scheme.getIsin(), scheme.getOpenUnits(), scheme.getCloseUnits()));
        }
        for (MfFolioSchemeValuation value : valuationRepository.findBySchemeIdIn(keyBySchemeId.keySet())) {
            String key = keyBySchemeId.get(value.getSchemeId());
            Scheme scheme = snapshot.schemes.get(key);
            snapshot.values.put(key, new Valuation(key,
                    scheme == null ? "" : scheme.amc,
                    value.getValueDate(), value.getCostValue(), value.getMarketValue()));
        }
        for (MfFolioSchemeTransaction row : transactionRepository.findBySchemeIdIn(keyBySchemeId.keySet())) {
            String key = keyBySchemeId.get(row.getSchemeId());
            snapshot.add(new Txn(key, row.getTxnDate(), row.getType(), row.getDescription(),
                    row.getAmount(), row.getUnits(), amcOf(snapshot, key)));
        }
        return snapshot;
    }

    private static String amcOf(Snapshot snapshot, String schemeKey) {
        Scheme scheme = snapshot.schemes.get(schemeKey);
        return scheme == null ? "" : scheme.amc;
    }

    // -------------------------------------------------------------- helpers

    /** Identity of a scheme across two uploads: its folio and its own name. */
    private static String schemeKey(String folioNo, String scheme) {
        return MfTxnIdentity.schemeKey(folioNo, scheme);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    // ------------------------------------------------------- report plumbing

    private static Map<String, Object> report(int id, String name) {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("id", id);
        report.put("name", name);
        report.put("status", "green");
        report.put("note", "");
        report.put("rows", new ArrayList<Map<String, Object>>());
        return report;
    }

    /** Adds one coloured row; keys stay in insertion order for the screen. */
    @SuppressWarnings("unchecked")
    private static void row(Map<String, Object> report, String tone, Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("tone", tone);
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            row.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        ((List<Map<String, Object>>) report.get("rows")).add(row);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> rows(Map<String, Object> report) {
        return (List<Map<String, Object>>) report.get("rows");
    }

    private static void finish(Map<String, Object> report, String status, String note) {
        report.put("status", status);
        report.put("note", note);
    }

    private static String overallStatus(List<Map<String, Object>> reports) {
        return reports.stream().anyMatch(r -> "red".equals(r.get("status"))) ? "RED" : "GREEN";
    }

    private static String str(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    // ------------------------------------------------------------ row models

    /** One ledger row of either side, carrying the AMC of its scheme. */
    private static final class Txn {
        final String schemeKey;
        final LocalDate date;
        final String type;
        final String description;
        final BigDecimal amount;
        final BigDecimal units;
        final String amc;
        /** Identity of the row across two uploads (MF.md 12a). */
        final String identity;

        Txn(String schemeKey, LocalDate date, String type, String description,
            BigDecimal amount, BigDecimal units, String amc) {
            this.schemeKey = schemeKey;
            this.date = date;
            this.type = type;
            this.description = description;
            this.amount = amount;
            this.units = units;
            this.amc = amc;
            this.identity = MfTxnIdentity.of(schemeKey, date, type, description, amount, units);
        }
    }

    /** The scheme both sides are compared under. */
    private static final class Scheme {
        final String key;
        final String folioNo;
        final String amc;
        final String isin;
        final BigDecimal open;
        final BigDecimal close;

        Scheme(String key, String folioNo, String amc, String isin,
               BigDecimal open, BigDecimal close) {
            this.key = key;
            this.folioNo = folioNo;
            this.amc = amc;
            this.isin = isin;
            this.open = open;
            this.close = close;
        }
    }

    private record Valuation(String key, String amc, LocalDate valueDate,
                             BigDecimal cost, BigDecimal market) {
    }

    /** Both sides of the comparison, keyed by the identity of their rows. */
    private static final class Snapshot {
        final List<Txn> transactions = new ArrayList<>();
        final Set<String> txnKeys = new HashSet<>();
        final Map<String, Scheme> schemes = new LinkedHashMap<>();
        final Map<String, Valuation> values = new LinkedHashMap<>();

        void add(Txn txn) {
            transactions.add(txn);
            txnKeys.add(txn.identity);
        }
    }
}
