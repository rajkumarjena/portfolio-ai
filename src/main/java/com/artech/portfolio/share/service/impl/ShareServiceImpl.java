package com.artech.portfolio.share.service.impl;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.share.dto.ShareHoldingRequest;
import com.artech.portfolio.share.dto.ShareHoldingRowView;
import com.artech.portfolio.share.dto.ShareHoldingUpdateRequest;
import com.artech.portfolio.share.dto.ShareHoldingsView;
import com.artech.portfolio.share.dto.ShareImportRowRequest;
import com.artech.portfolio.share.dto.ShareImportRowView;
import com.artech.portfolio.share.dto.ShareTotalsView;
import com.artech.portfolio.share.entity.ShareHolding;
import com.artech.portfolio.share.entity.ShareImportRow;
import com.artech.portfolio.share.parser.CdslHoldingParser;
import com.artech.portfolio.share.parser.ParsedHolding;
import com.artech.portfolio.share.repository.ShareHoldingRepository;
import com.artech.portfolio.share.repository.ShareImportRowRepository;
import com.artech.portfolio.share.service.ShareService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * SHARE_V1/SHARE_V2: My Share Holdings and Import Share Price. Every query and
 * write is scoped to the signed-in client. The DP ID, Client ID and uploaded
 * report are used only inside one import call and are never saved (SHARE_V1
 * B.g/h).
 */
@Service
public class ShareServiceImpl implements ShareService {

    private static final String PENDING_INSERT = "INSERT";
    private static final String PENDING_UPDATE = "UPDATE";
    private static final Pattern ISIN = Pattern.compile("^[A-Za-z0-9]+$");
    private static final BigDecimal ZERO_2 = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal ZERO_4 = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    private static final String DUPLICATE_ISIN = "A stock with this ISIN is already in the grid";

    private final ShareHoldingRepository holdingRepository;
    private final ShareImportRowRepository importRowRepository;
    private final CdslHoldingParser parser;
    private final CurrentUserService currentUserService;
    private final Clock clock;

    public ShareServiceImpl(ShareHoldingRepository holdingRepository,
                            ShareImportRowRepository importRowRepository,
                            CdslHoldingParser parser,
                            CurrentUserService currentUserService,
                            Clock clock) {
        this.holdingRepository = holdingRepository;
        this.importRowRepository = importRowRepository;
        this.parser = parser;
        this.currentUserService = currentUserService;
        this.clock = clock;
    }

    // ------------------------------------------------------ My Share Holdings --

    @Override
    @Transactional(readOnly = true)
    public ShareHoldingsView holdings() {
        Client me = currentUserService.requireClient();
        return buildView(me.getId());
    }

    @Override
    @Transactional
    public ShareHoldingsView addHolding(ShareHoldingRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Stock details are required");
        }
        Client me = currentUserService.requireClient();
        String isin = normalizeIsin(request.getIsin());
        String context = stockLabel(request.getDescription(), isin);
        if (holdingRepository.findByClientIdAndIsin(me.getId(), isin).isPresent()) {
            throw new IllegalArgumentException(withStock(DUPLICATE_ISIN, context));
        }
        ShareHolding holding = new ShareHolding();
        holding.setClient(me);
        holding.setIsin(isin);
        holding.setDescription(trimToNull(request.getDescription()));
        holding.setCurrentBalance(amount(context, "Current Balance", request.getCurrentBalance(), true, true));
        holding.setPledgeBalance(amount(context, "Pledge Balance", request.getPledgeBalance(), false, true));
        holding.setAvgBuyPrice(amount(context, "AVG Buy Price", request.getAvgBuyPrice(), true, false));
        holding.setClosingPrice(amount(context, "Closing Price", request.getClosingPrice(), true, false));
        Instant now = Instant.now(clock);
        holding.setCreatedAt(now);
        holding.setUpdatedAt(now);
        holdingRepository.save(holding);
        return buildView(me.getId());
    }

    /**
     * SHARE_V2 3/4: one "Add and Save Changes" call saves the modified rows and
     * the new stock row in one transaction. Everything is validated before any
     * row is written, so a failure changes nothing.
     */
    @Override
    @Transactional
    public ShareHoldingsView saveHoldings(List<ShareHoldingRequest> requests) {
        Client me = currentUserService.requireClient();
        if (requests == null || requests.isEmpty()) {
            return buildView(me.getId());
        }
        Instant now = Instant.now(clock);
        List<ShareHolding> toSave = new ArrayList<>();
        Set<String> newIsins = new HashSet<>();
        for (ShareHoldingRequest request : requests) {
            if (request == null) {
                throw new IllegalArgumentException("Stock details are required");
            }
            if (request.getId() == null) {
                String isin = normalizeIsin(request.getIsin());
                String context = stockLabel(request.getDescription(), isin);
                if (!newIsins.add(isin)
                        || holdingRepository.findByClientIdAndIsin(me.getId(), isin).isPresent()) {
                    throw new IllegalArgumentException(withStock(DUPLICATE_ISIN, context));
                }
                ShareHolding holding = new ShareHolding();
                holding.setClient(me);
                holding.setIsin(isin);
                holding.setDescription(trimToNull(request.getDescription()));
                holding.setCurrentBalance(amount(context, "Current Balance", request.getCurrentBalance(), true, true));
                holding.setPledgeBalance(amount(context, "Pledge Balance", request.getPledgeBalance(), false, true));
                holding.setAvgBuyPrice(amount(context, "AVG Buy Price", request.getAvgBuyPrice(), true, false));
                holding.setClosingPrice(amount(context, "Closing Price", request.getClosingPrice(), true, false));
                holding.setCreatedAt(now);
                holding.setUpdatedAt(now);
                toSave.add(holding);
            } else {
                ShareHolding holding = owned(me.getId(), request.getId());
                String context = stockLabel(holding.getDescription(), holding.getIsin());
                holding.setCurrentBalance(amount(context, "Current Balance", request.getCurrentBalance(), true, true));
                holding.setPledgeBalance(amount(context, "Pledge Balance", request.getPledgeBalance(), false, true));
                holding.setAvgBuyPrice(amount(context, "AVG Buy Price", request.getAvgBuyPrice(), true, false));
                holding.setClosingPrice(amount(context, "Closing Price", request.getClosingPrice(), true, false));
                holding.setUpdatedAt(now);
                toSave.add(holding);
            }
        }
        holdingRepository.saveAll(toSave);
        return buildView(me.getId());
    }

    @Override
    @Transactional
    public ShareHoldingsView updateHolding(Long holdingId, ShareHoldingUpdateRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Stock details are required");
        }
        Client me = currentUserService.requireClient();
        ShareHolding holding = owned(me.getId(), holdingId);
        String context = stockLabel(holding.getDescription(), holding.getIsin());
        holding.setCurrentBalance(amount(context, "Current Balance", request.getCurrentBalance(), true, true));
        holding.setPledgeBalance(amount(context, "Pledge Balance", request.getPledgeBalance(), false, true));
        holding.setAvgBuyPrice(amount(context, "AVG Buy Price", request.getAvgBuyPrice(), true, false));
        holding.setClosingPrice(amount(context, "Closing Price", request.getClosingPrice(), true, false));
        holding.setUpdatedAt(Instant.now(clock));
        holdingRepository.save(holding);
        return buildView(me.getId());
    }

    @Override
    @Transactional
    public ShareHoldingsView deleteHolding(Long holdingId) {
        Client me = currentUserService.requireClient();
        ShareHolding holding = owned(me.getId(), holdingId);
        holdingRepository.delete(holding);
        return buildView(me.getId());
    }

    @Override
    @Transactional
    public ShareHoldingsView acceptHolding(Long holdingId) {
        Client me = currentUserService.requireClient();
        ShareHolding holding = owned(me.getId(), holdingId);
        if (holding.getPendingType() != null) {
            holding.setPendingType(null);
            clearPrevious(holding);
            holding.setUpdatedAt(Instant.now(clock));
            holdingRepository.save(holding);
        }
        return buildView(me.getId());
    }

    @Override
    @Transactional
    public ShareHoldingsView rejectHolding(Long holdingId) {
        Client me = currentUserService.requireClient();
        ShareHolding holding = owned(me.getId(), holdingId);
        if (PENDING_INSERT.equals(holding.getPendingType())) {
            holdingRepository.delete(holding);
        } else if (PENDING_UPDATE.equals(holding.getPendingType())) {
            holding.setDescription(holding.getPreviousDescription());
            holding.setCurrentBalance(holding.getPreviousCurrentBalance());
            holding.setPledgeBalance(holding.getPreviousPledgeBalance());
            holding.setClosingPrice(holding.getPreviousClosingPrice());
            holding.setPendingType(null);
            clearPrevious(holding);
            holding.setUpdatedAt(Instant.now(clock));
            holdingRepository.save(holding);
        }
        return buildView(me.getId());
    }

    // ----------------------------------------------------- Import Share Price --

    @Override
    @Transactional(readOnly = true)
    public List<ShareImportRowView> importRows() {
        Client me = currentUserService.requireClient();
        return importViews(me.getId());
    }

    @Override
    public List<ShareImportRowView> importReport(byte[] pdfBytes, String dpId, String clientId) {
        if (dpId == null || dpId.isBlank() || clientId == null || clientId.isBlank()) {
            throw new IllegalArgumentException("DP ID and Client ID are required to read the CDSL report");
        }
        Client me = currentUserService.requireClient();
        // OCR runs outside any database transaction so the single SQLite writer
        // connection is not held while the pages are read.
        List<ParsedHolding> parsed = parser.parse(pdfBytes, dpId, clientId);
        List<ShareImportRow> previous =
                importRowRepository.findByClientIdOrderBySortOrderAscIdAsc(me.getId());
        if (!previous.isEmpty()) {
            importRowRepository.deleteAll(previous);
        }
        List<ShareImportRow> rows = new ArrayList<>();
        int order = 0;
        for (ParsedHolding holding : parsed) {
            ShareImportRow row = new ShareImportRow();
            row.setClient(me);
            row.setIsin(holding.isin());
            row.setDescription(trimToNull(holding.description()));
            row.setCurrentBalance(scale4(holding.currentBalance()));
            row.setPledgeBalance(scale4(holding.pledgeBalance()));
            row.setClosingPrice(scale4(holding.closingPrice()));
            row.setSortOrder(order++);
            rows.add(row);
        }
        importRowRepository.saveAll(rows);
        return toImportViews(rows);
    }

    @Override
    @Transactional
    public List<ShareImportRowView> updateImportRow(Long rowId, ShareImportRowRequest request) {
        Client me = currentUserService.requireClient();
        ShareImportRow row = ownedImport(me.getId(), rowId);
        if (request != null) {
            String context = stockLabel(row.getDescription(), row.getIsin());
            row.setCurrentBalance(optionalAmount(context, "Current Balance", request.getCurrentBalance(), true));
            row.setPledgeBalance(optionalAmount(context, "Pledge Balance", request.getPledgeBalance(), true));
            row.setClosingPrice(optionalAmount(context, "Closing Price", request.getClosingPrice(), false));
            importRowRepository.save(row);
        }
        return importViews(me.getId());
    }

    @Override
    @Transactional
    public List<ShareImportRowView> acceptImportRow(Long rowId, ShareImportRowRequest request) {
        Client me = currentUserService.requireClient();
        ShareImportRow row = ownedImport(me.getId(), rowId);
        if (request != null) {
            String context = stockLabel(row.getDescription(), row.getIsin());
            if (request.getCurrentBalance() != null) {
                row.setCurrentBalance(amount(context, "Current Balance", request.getCurrentBalance(), true, true));
            }
            if (request.getPledgeBalance() != null) {
                row.setPledgeBalance(amount(context, "Pledge Balance", request.getPledgeBalance(), true, true));
            }
            if (request.getClosingPrice() != null) {
                row.setClosingPrice(amount(context, "Closing Price", request.getClosingPrice(), true, false));
            }
        }
        acceptRowIntoHoldings(me.getId(), row, Instant.now(clock));
        importRowRepository.delete(row);
        return importViews(me.getId());
    }

    /**
     * SHARE_V2 D/F: Accept All. Every Import Entry Grid record is validated and
     * accepted into My Share Holdings in one transaction, then removed from the
     * Import Entry Grid. If any record fails validation nothing changes.
     */
    @Override
    @Transactional
    public List<ShareImportRowView> acceptAllImportRows(List<ShareImportRowRequest> items) {
        Client me = currentUserService.requireClient();
        Map<Long, ShareImportRowRequest> byId = new HashMap<>();
        if (items != null) {
            for (ShareImportRowRequest item : items) {
                if (item != null && item.getId() != null) {
                    byId.put(item.getId(), item);
                }
            }
        }
        List<ShareImportRow> rows =
                importRowRepository.findByClientIdOrderBySortOrderAscIdAsc(me.getId());
        List<ShareImportRow> validated = new ArrayList<>();
        for (ShareImportRow row : rows) {
            ShareImportRowRequest item = byId.remove(row.getId());
            if (item != null) {
                if (item.getCurrentBalance() != null) {
                    row.setCurrentBalance(item.getCurrentBalance());
                }
                if (item.getPledgeBalance() != null) {
                    row.setPledgeBalance(item.getPledgeBalance());
                }
                if (item.getClosingPrice() != null) {
                    row.setClosingPrice(item.getClosingPrice());
                }
            }
            String context = stockLabel(row.getDescription(), row.getIsin());
            row.setCurrentBalance(amount(context, "Current Balance", row.getCurrentBalance(), true, true));
            row.setPledgeBalance(amount(context, "Pledge Balance", row.getPledgeBalance(), true, true));
            row.setClosingPrice(amount(context, "Closing Price", row.getClosingPrice(), true, false));
            validated.add(row);
        }
        if (!byId.isEmpty()) {
            throw new IllegalArgumentException("Import record not found");
        }
        Instant now = Instant.now(clock);
        for (ShareImportRow row : validated) {
            acceptRowIntoHoldings(me.getId(), row, now);
        }
        importRowRepository.deleteAll(validated);
        return importViews(me.getId());
    }

    /** SHARE_V2 E/F: Reject All removes every Import Entry Grid record at once. */
    @Override
    @Transactional
    public List<ShareImportRowView> rejectAllImportRows() {
        Client me = currentUserService.requireClient();
        List<ShareImportRow> rows =
                importRowRepository.findByClientIdOrderBySortOrderAscIdAsc(me.getId());
        if (!rows.isEmpty()) {
            importRowRepository.deleteAll(rows);
        }
        return importViews(me.getId());
    }

    @Override
    @Transactional
    public List<ShareImportRowView> rejectImportRow(Long rowId) {
        Client me = currentUserService.requireClient();
        ShareImportRow row = ownedImport(me.getId(), rowId);
        importRowRepository.delete(row);
        return importViews(me.getId());
    }

    // ------------------------------------------------------------- helpers --

    /**
     * SHARE_V1 B.f: moves one validated Import Entry Grid record into My Share
     * Holdings as a highlighted INSERT or UPDATE row waiting for review there.
     */
    private void acceptRowIntoHoldings(Long clientId, ShareImportRow row, Instant now) {
        String context = stockLabel(row.getDescription(), row.getIsin());
        row.setCurrentBalance(amount(context, "Current Balance", row.getCurrentBalance(), true, true));
        row.setPledgeBalance(amount(context, "Pledge Balance", row.getPledgeBalance(), true, true));
        row.setClosingPrice(amount(context, "Closing Price", row.getClosingPrice(), true, false));
        ShareHolding holding = holdingRepository
                .findByClientIdAndIsin(clientId, row.getIsin()).orElse(null);
        if (holding == null) {
            holding = new ShareHolding();
            holding.setClient(row.getClient());
            holding.setIsin(row.getIsin());
            holding.setDescription(row.getDescription());
            holding.setCurrentBalance(row.getCurrentBalance());
            holding.setPledgeBalance(row.getPledgeBalance());
            holding.setClosingPrice(row.getClosingPrice());
            holding.setAvgBuyPrice(ZERO_4);
            holding.setPendingType(PENDING_INSERT);
            holding.setCreatedAt(now);
            holding.setUpdatedAt(now);
            holdingRepository.save(holding);
        } else if (differs(holding, row)) {
            if (PENDING_INSERT.equals(holding.getPendingType())) {
                // still a new stock waiting for review: keep it an INSERT
                holding.setDescription(row.getDescription());
                holding.setCurrentBalance(row.getCurrentBalance());
                holding.setPledgeBalance(row.getPledgeBalance());
                holding.setClosingPrice(row.getClosingPrice());
            } else {
                if (!PENDING_UPDATE.equals(holding.getPendingType())) {
                    holding.setPreviousDescription(holding.getDescription());
                    holding.setPreviousCurrentBalance(holding.getCurrentBalance());
                    holding.setPreviousPledgeBalance(holding.getPledgeBalance());
                    holding.setPreviousClosingPrice(holding.getClosingPrice());
                }
                holding.setDescription(row.getDescription());
                holding.setCurrentBalance(row.getCurrentBalance());
                holding.setPledgeBalance(row.getPledgeBalance());
                holding.setClosingPrice(row.getClosingPrice());
                holding.setPendingType(PENDING_UPDATE);
            }
            holding.setUpdatedAt(now);
            holdingRepository.save(holding);
        }
    }

    private ShareHoldingsView buildView(Long clientId) {
        ShareHoldingsView view = new ShareHoldingsView();
        BigDecimal investment = BigDecimal.ZERO;
        BigDecimal currentValue = BigDecimal.ZERO;
        for (ShareHolding holding : holdingRepository.findByClientIdOrderByIsinAscIdAsc(clientId)) {
            ShareHoldingRowView row = holdingRow(holding);
            view.getRows().add(row);
            investment = investment.add(nz(row.getAvgBuyPrice()).multiply(nz(row.getCurrentBalance())));
            currentValue = currentValue.add(nz(row.getValue()));
        }
        ShareTotalsView totals = new ShareTotalsView();
        totals.setInvestment(investment.setScale(2, RoundingMode.HALF_UP));
        totals.setCurrentValue(currentValue.setScale(2, RoundingMode.HALF_UP));
        if (totals.getInvestment().signum() == 0) {
            totals.setReturnPct(ZERO_2);
        } else {
            totals.setReturnPct(totals.getCurrentValue().subtract(totals.getInvestment())
                    .multiply(BigDecimal.valueOf(100))
                    .divide(totals.getInvestment(), 2, RoundingMode.HALF_UP));
        }
        view.setTotals(totals);
        return view;
    }

    private ShareHoldingRowView holdingRow(ShareHolding holding) {
        ShareHoldingRowView row = new ShareHoldingRowView();
        row.setId(holding.getId());
        row.setIsin(holding.getIsin());
        row.setDescription(holding.getDescription());
        row.setCurrentBalance(holding.getCurrentBalance());
        row.setPledgeBalance(holding.getPledgeBalance());
        row.setAvgBuyPrice(holding.getAvgBuyPrice());
        row.setClosingPrice(holding.getClosingPrice());
        row.setValue(value(holding.getCurrentBalance(), holding.getClosingPrice()));
        row.setPending(holding.getPendingType() != null);
        row.setPendingType(holding.getPendingType());
        return row;
    }

    /** SHARE_V1 A.5: Value = Current Balance x Closing Price, rounded to 2 decimals. */
    static BigDecimal value(BigDecimal currentBalance, BigDecimal closingPrice) {
        if (currentBalance == null || closingPrice == null) {
            return ZERO_2;
        }
        return currentBalance.multiply(closingPrice).setScale(2, RoundingMode.HALF_UP);
    }

    private List<ShareImportRowView> importViews(Long clientId) {
        return toImportViews(importRowRepository.findByClientIdOrderBySortOrderAscIdAsc(clientId));
    }

    private static List<ShareImportRowView> toImportViews(List<ShareImportRow> rows) {
        List<ShareImportRowView> views = new ArrayList<>();
        for (ShareImportRow row : rows) {
            ShareImportRowView view = new ShareImportRowView();
            view.setId(row.getId());
            view.setIsin(row.getIsin());
            view.setDescription(row.getDescription());
            view.setCurrentBalance(row.getCurrentBalance());
            view.setPledgeBalance(row.getPledgeBalance());
            view.setClosingPrice(row.getClosingPrice());
            views.add(view);
        }
        return views;
    }

    private ShareHolding owned(Long clientId, Long holdingId) {
        return holdingRepository.findByIdAndClientId(holdingId, clientId)
                .orElseThrow(() -> new IllegalArgumentException("Stock not found"));
    }

    private ShareImportRow ownedImport(Long clientId, Long rowId) {
        return importRowRepository.findByIdAndClientId(rowId, clientId)
                .orElseThrow(() -> new IllegalArgumentException("Import record not found"));
    }

    private static boolean differs(ShareHolding holding, ShareImportRow row) {
        if (!sameText(holding.getDescription(), row.getDescription())) {
            return true;
        }
        return !sameNumber(holding.getCurrentBalance(), row.getCurrentBalance())
                || !sameNumber(holding.getPledgeBalance(), row.getPledgeBalance())
                || !sameNumber(holding.getClosingPrice(), row.getClosingPrice());
    }

    private static boolean sameText(String a, String b) {
        return trimToNull(a) == null ? trimToNull(b) == null
                : trimToNull(a).equalsIgnoreCase(trimToNull(b));
    }

    private static boolean sameNumber(BigDecimal a, BigDecimal b) {
        return nz(a).compareTo(nz(b)) == 0;
    }

    private static void clearPrevious(ShareHolding holding) {
        holding.setPreviousDescription(null);
        holding.setPreviousCurrentBalance(null);
        holding.setPreviousPledgeBalance(null);
        holding.setPreviousClosingPrice(null);
    }

    /**
     * SHARE_V2 1: ISIN is required, contains only letters and numbers (any
     * length), and is unique per client.
     */
    private static String normalizeIsin(String raw) {
        String isin = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (isin.isEmpty()) {
            throw new IllegalArgumentException("ISIN is required");
        }
        if (!ISIN.matcher(isin).matches()) {
            throw new IllegalArgumentException("ISIN can contain only letters and numbers");
        }
        return isin;
    }

    /** Name of the stock for error messages: ISIN Description, else the ISIN. */
    private static String stockLabel(String description, String isin) {
        String desc = trimToNull(description);
        if (desc != null) {
            return desc;
        }
        return trimToNull(isin);
    }

    /** Adds the stock name to an error message so the user knows which row failed. */
    private static String withStock(String message, String context) {
        return context == null ? message : message + " (" + context + ")";
    }

    /**
     * SHARE_V2 2/G: balances must be whole numbers; AVG Buy Price and Closing
     * Price can be whole numbers or decimals. Negative values are not allowed.
     */
    private static BigDecimal amount(String context, String label, BigDecimal value,
                                     boolean required, boolean whole) {
        String message = amountError(label, value, required, whole);
        if (message != null) {
            throw new IllegalArgumentException(withStock(message, context));
        }
        return value == null ? ZERO_4 : value.setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal optionalAmount(String context, String label, BigDecimal value,
                                             boolean whole) {
        if (value == null) {
            return null;
        }
        String message = amountError(label, value, false, whole);
        if (message != null) {
            throw new IllegalArgumentException(withStock(message, context));
        }
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    private static String amountError(String label, BigDecimal value, boolean required, boolean whole) {
        if (value == null) {
            if (required) {
                return label + " is required";
            }
            return null;
        }
        if (value.signum() < 0) {
            return label + " cannot be negative";
        }
        if (whole && value.stripTrailingZeros().scale() > 0) {
            return label + " must be a whole number";
        }
        return null;
    }

    private static BigDecimal scale4(BigDecimal value) {
        return value == null ? null : value.setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
