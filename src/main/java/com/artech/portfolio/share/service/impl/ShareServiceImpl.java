package com.artech.portfolio.share.service.impl;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.dto.ClientOptionView;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.client.util.FamilyClients;
import com.artech.portfolio.share.dto.MarketPriceReviewRowView;
import com.artech.portfolio.share.dto.MarketPriceRowView;
import com.artech.portfolio.share.dto.MarketPriceUpdateRequest;
import com.artech.portfolio.share.dto.ShareDematAccountRequest;
import com.artech.portfolio.share.dto.ShareDematAccountView;
import com.artech.portfolio.share.dto.ShareDematInvestorRequest;
import com.artech.portfolio.share.dto.ShareDematInvestorView;
import com.artech.portfolio.share.dto.ShareHoldingRequest;
import com.artech.portfolio.share.dto.ShareHoldingRowView;
import com.artech.portfolio.share.dto.ShareHoldingUpdateRequest;
import com.artech.portfolio.share.dto.ShareHoldingsView;
import com.artech.portfolio.share.dto.ShareImportRowRequest;
import com.artech.portfolio.share.dto.ShareImportRowView;
import com.artech.portfolio.share.dto.ShareInvestorMappingRequest;
import com.artech.portfolio.share.dto.ShareInvestorMappingRowRequest;
import com.artech.portfolio.share.dto.ShareInvestorMappingRowView;
import com.artech.portfolio.share.dto.ShareInvestorMappingView;
import com.artech.portfolio.share.dto.ShareTotalsView;
import com.artech.portfolio.share.entity.ShareDematAccount;
import com.artech.portfolio.share.entity.ShareDematInvestor;
import com.artech.portfolio.share.entity.ShareHolding;
import com.artech.portfolio.share.entity.ShareHoldingInvestor;
import com.artech.portfolio.share.entity.MarketPriceReview;
import com.artech.portfolio.share.entity.MarketSharePrice;
import com.artech.portfolio.share.entity.ShareImportRow;
import com.artech.portfolio.share.parser.CdslHoldingParser;
import com.artech.portfolio.share.parser.ParsedHolding;
import com.artech.portfolio.share.parser.ParsedReport;
import com.artech.portfolio.share.repository.MarketPriceReviewRepository;
import com.artech.portfolio.share.repository.MarketSharePriceRepository;
import com.artech.portfolio.share.repository.ShareDematAccountRepository;
import com.artech.portfolio.share.repository.ShareDematInvestorRepository;
import com.artech.portfolio.share.repository.ShareHoldingInvestorRepository;
import com.artech.portfolio.share.repository.ShareHoldingRepository;
import com.artech.portfolio.share.repository.ShareImportRowRepository;
import com.artech.portfolio.share.service.ShareService;
import com.artech.portfolio.report.dto.InvestmentReportRowView;
import com.artech.portfolio.report.dto.InvestmentReportView;
import com.artech.portfolio.report.util.InvestmentReportCalculator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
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
    private static final String HOLDING_TYPE_PRIMARY = "Primary Market(IPO)";
    private static final String HOLDING_TYPE_SECONDARY = "Secondary Market";
    private static final int REVIEW_RETENTION_DAYS = 30;

    private final ShareHoldingRepository holdingRepository;
    private final ShareImportRowRepository importRowRepository;
    private final ShareDematAccountRepository dematAccountRepository;
    private final ShareDematInvestorRepository dematInvestorRepository;
    private final ShareHoldingInvestorRepository holdingInvestorRepository;
    private final MarketSharePriceRepository marketPriceRepository;
    private final MarketPriceReviewRepository reviewRepository;
    private final CdslHoldingParser parser;
    private final CurrentUserService currentUserService;
    private final Clock clock;

    public ShareServiceImpl(ShareHoldingRepository holdingRepository,
                            ShareImportRowRepository importRowRepository,
                            ShareDematAccountRepository dematAccountRepository,
                            ShareDematInvestorRepository dematInvestorRepository,
                            ShareHoldingInvestorRepository holdingInvestorRepository,
                            MarketSharePriceRepository marketPriceRepository,
                            MarketPriceReviewRepository reviewRepository,
                            CdslHoldingParser parser,
                            CurrentUserService currentUserService,
                            Clock clock) {
        this.holdingRepository = holdingRepository;
        this.importRowRepository = importRowRepository;
        this.dematAccountRepository = dematAccountRepository;
        this.dematInvestorRepository = dematInvestorRepository;
        this.holdingInvestorRepository = holdingInvestorRepository;
        this.marketPriceRepository = marketPriceRepository;
        this.reviewRepository = reviewRepository;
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
        BigDecimal closingPrice = amount(context, "Closing Price", request.getClosingPrice(), true, false);
        Instant now = Instant.now(clock);
        applyHoldingMarketPrice(me.getId(), isin, request.getDescription(), closingPrice);
        ShareHolding holding = new ShareHolding();
        holding.setClient(me);
        holding.setIsin(isin);
        holding.setCurrentBalance(amount(context, "Current Balance", request.getCurrentBalance(), true, true));
        holding.setPledgeBalance(amount(context, "Pledge Balance", request.getPledgeBalance(), false, true));
        holding.setAvgBuyPrice(amount(context, "AVG Buy Price", request.getAvgBuyPrice(), true, false));
        holding.setCreatedAt(now);
        holding.setUpdatedAt(now);
        holding = holdingRepository.save(holding);
        applyDefaultMapping(me.getId(), holding, now);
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
                BigDecimal closingPrice = amount(context, "Closing Price", request.getClosingPrice(), true, false);
                applyHoldingMarketPrice(me.getId(), isin, request.getDescription(), closingPrice);
                ShareHolding holding = new ShareHolding();
                holding.setClient(me);
                holding.setIsin(isin);
                holding.setCurrentBalance(amount(context, "Current Balance", request.getCurrentBalance(), true, true));
                holding.setPledgeBalance(amount(context, "Pledge Balance", request.getPledgeBalance(), false, true));
                holding.setAvgBuyPrice(amount(context, "AVG Buy Price", request.getAvgBuyPrice(), true, false));
                holding.setCreatedAt(now);
                holding.setUpdatedAt(now);
                toSave.add(holding);
            } else {
                ShareHolding holding = owned(me.getId(), request.getId());
                String context = stockLabel(marketDescription(holding.getIsin()), holding.getIsin());
                holding.setCurrentBalance(amount(context, "Current Balance", request.getCurrentBalance(), true, true));
                holding.setPledgeBalance(amount(context, "Pledge Balance", request.getPledgeBalance(), false, true));
                holding.setAvgBuyPrice(amount(context, "AVG Buy Price", request.getAvgBuyPrice(), true, false));
                holding.setUpdatedAt(now);
                toSave.add(holding);
            }
        }
        holdingRepository.saveAll(toSave);
        for (ShareHolding saved : toSave) {
            applyDefaultMapping(me.getId(), saved, now);
        }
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
        String context = stockLabel(marketDescription(holding.getIsin()), holding.getIsin());
        holding.setCurrentBalance(amount(context, "Current Balance", request.getCurrentBalance(), true, true));
        holding.setPledgeBalance(amount(context, "Pledge Balance", request.getPledgeBalance(), false, true));
        holding.setAvgBuyPrice(amount(context, "AVG Buy Price", request.getAvgBuyPrice(), true, false));
        holding.setUpdatedAt(Instant.now(clock));
        holdingRepository.save(holding);
        return buildView(me.getId());
    }

    @Override
    @Transactional
    public ShareHoldingsView deleteHolding(Long holdingId) {
        Client me = currentUserService.requireClient();
        ShareHolding holding = owned(me.getId(), holdingId);
        deleteMappings(holdingId);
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
            deleteMappings(holding.getId());
            holdingRepository.delete(holding);
        } else if (PENDING_UPDATE.equals(holding.getPendingType())) {
            holding.setCurrentBalance(holding.getPreviousCurrentBalance());
            holding.setPledgeBalance(holding.getPreviousPledgeBalance());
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
        ParsedReport parsed = parser.parse(pdfBytes, dpId, clientId);
        LocalDate statementDate = parsed.statementDate() != null
                ? parsed.statementDate() : LocalDate.now(clock);
        List<ShareImportRow> previous =
                importRowRepository.findByClientIdOrderBySortOrderAscIdAsc(me.getId());
        if (!previous.isEmpty()) {
            importRowRepository.deleteAll(previous);
        }
        List<ShareImportRow> rows = new ArrayList<>();
        int order = 0;
        for (ParsedHolding holding : parsed.holdings()) {
            ShareImportRow row = new ShareImportRow();
            row.setClient(me);
            row.setIsin(holding.isin());
            row.setDescription(trimToNull(holding.description()));
            row.setCurrentBalance(scale4(holding.currentBalance()));
            row.setPledgeBalance(scale4(holding.pledgeBalance()));
            row.setClosingPrice(scale4(holding.closingPrice()));
            row.setStatementDate(statementDate);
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

    // --------------------------------------- Share Holding Configuration --

    @Override
    @Transactional(readOnly = true)
    public List<ShareDematAccountView> dematAccounts() {
        Client me = currentUserService.requireClient();
        return dematAccountViews(me.getId());
    }

    /**
     * SHARE_V3 3-10: saves one demat account with its investors. At least one
     * investor name is required, exactly one investor is primary, and when
     * the new account is primary the old primary account becomes non-primary.
     */
    @Override
    @Transactional
    public ShareDematAccountView saveDematAccount(ShareDematAccountRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Demat account details are required");
        }
        Client me = currentUserService.requireClient();
        String dematNumber = trimToNull(request.getDematAccountNumber());
        if (dematNumber == null) {
            throw new IllegalArgumentException("Demat Account Number is required");
        }
        if (dematAccountRepository.countByClientIdAndDematAccountNumberIgnoreCase(
                me.getId(), dematNumber) > 0) {
            throw new IllegalArgumentException(
                    "A configuration with this Demat Account Number already exists");
        }
        Map<Long, Client> family = FamilyClients.options(me);
        List<ShareDematInvestorRequest> investorRequests = validInvestorRequests(request, family);
        int primaryIndex = primaryInvestorIndex(investorRequests);
        Instant now = Instant.now(clock);
        boolean primaryDemat = request.isPrimaryDemat()
                || dematAccountRepository.findByClientIdAndPrimaryDematTrue(me.getId()).isEmpty();
        if (primaryDemat) {
            demotePrimaryDemats(me.getId(), null, now);
        }
        ShareDematAccount account = new ShareDematAccount();
        account.setClient(me);
        account.setBrokerName(trimToNull(request.getBrokerName()));
        account.setDematAccountNumber(dematNumber);
        account.setNotes(trimToNull(request.getNotes()));
        account.setPrimaryDemat(primaryDemat);
        account.setCreatedAt(now);
        account.setUpdatedAt(now);
        account = dematAccountRepository.save(account);
        int order = 0;
        for (int i = 0; i < investorRequests.size(); i++) {
            ShareDematInvestor investor = new ShareDematInvestor();
            investor.setDematAccount(account);
            investor.setClient(FamilyClients.require(
                    family, investorRequests.get(i).getClientId()));
            investor.setPrimaryInvestor(i == primaryIndex);
            investor.setSortOrder(order++);
            dematInvestorRepository.save(investor);
        }
        return dematAccountView(account);
    }

    /** SHARE_V4 #2: edit a saved demat account configuration. */
    @Override
    @Transactional
    public ShareDematAccountView updateDematAccount(Long accountId,
                                                    ShareDematAccountRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Demat account details are required");
        }
        Client me = currentUserService.requireClient();
        ShareDematAccount account = dematAccountRepository
                .findByIdAndClientId(accountId, me.getId())
                .orElseThrow(() -> new IllegalArgumentException("Demat account not found"));
        String dematNumber = trimToNull(request.getDematAccountNumber());
        if (dematNumber == null) {
            throw new IllegalArgumentException("Demat Account Number is required");
        }
        if (dematAccountRepository.countByClientIdAndDematAccountNumberIgnoreCaseExcludingId(
                me.getId(), dematNumber, accountId) > 0) {
            throw new IllegalArgumentException(
                    "A configuration with this Demat Account Number already exists");
        }
        Map<Long, Client> family = FamilyClients.options(me);
        List<ShareDematInvestorRequest> investorRequests = validInvestorRequests(request, family);
        int primaryIndex = primaryInvestorIndex(investorRequests);
        List<ShareDematInvestor> existing = new ArrayList<>(
                dematInvestorRepository.findByDematAccount_IdOrderBySortOrderAscIdAsc(accountId));
        List<ShareDematInvestor> ordered = new ArrayList<>();
        for (int i = 0; i < investorRequests.size(); i++) {
            ShareDematInvestorRequest investorRequest = investorRequests.get(i);
            Client investorClient = FamilyClients.require(family, investorRequest.getClientId());
            ShareDematInvestor found = null;
            if (investorRequest.getId() != null) {
                for (ShareDematInvestor investor : existing) {
                    if (investor.getId().equals(investorRequest.getId())) {
                        found = investor;
                        break;
                    }
                }
            }
            if (found == null) {
                for (ShareDematInvestor investor : existing) {
                    if (!ordered.contains(investor)
                            && investorClient.getId().equals(investor.getClientId())) {
                        found = investor;
                        break;
                    }
                }
            }
            if (found == null) {
                found = new ShareDematInvestor();
                found.setDematAccount(account);
            }
            found.setClient(investorClient);
            found.setPrimaryInvestor(i == primaryIndex);
            ordered.add(found);
        }
        for (ShareDematInvestor investor : existing) {
            if (!ordered.contains(investor)
                    && holdingInvestorRepository.countByInvestorId(investor.getId()) > 0) {
                throw new IllegalArgumentException("Investor " + investorLabel(investor)
                        + " is used in Investor Mapping and cannot be removed");
            }
        }
        for (ShareDematInvestor investor : existing) {
            if (!ordered.contains(investor) && investor.getId() != null) {
                dematInvestorRepository.delete(investor);
            }
        }
        Instant now = Instant.now(clock);
        if (request.isPrimaryDemat()) {
            demotePrimaryDemats(me.getId(), accountId, now);
            account.setPrimaryDemat(true);
        } else if (account.isPrimaryDemat()) {
            boolean otherPrimary = false;
            for (ShareDematAccount other :
                    dematAccountRepository.findByClientIdAndPrimaryDematTrue(me.getId())) {
                if (!other.getId().equals(accountId)) {
                    otherPrimary = true;
                    break;
                }
            }
            if (!otherPrimary) {
                throw new IllegalArgumentException(
                        "At least one demat account must be marked as Primary Demat Account");
            }
        }
        account.setBrokerName(trimToNull(request.getBrokerName()));
        account.setDematAccountNumber(dematNumber);
        account.setNotes(trimToNull(request.getNotes()));
        account.setUpdatedAt(now);
        account = dematAccountRepository.save(account);
        int order = 0;
        for (ShareDematInvestor investor : ordered) {
            investor.setSortOrder(order++);
            dematInvestorRepository.save(investor);
        }
        return dematAccountView(account);
    }

    // ------------------------------------------------------ Investor Mapping --

    @Override
    @Transactional
    public ShareInvestorMappingView investorMapping(Long holdingId) {
        Client me = currentUserService.requireClient();
        ShareHolding holding = owned(me.getId(), holdingId);
        applyDefaultMapping(me.getId(), holding, Instant.now(clock));
        return mappingView(me.getId(), holding);
    }

    /**
     * SHARE_V3 d-f: replaces the Investor Mapping rows of one holding. The sum
     * of all investor shares must equal the holding Current Balance.
     */
    @Override
    @Transactional
    public ShareInvestorMappingView saveInvestorMapping(Long holdingId,
                                                        ShareInvestorMappingRequest request) {
        Client me = currentUserService.requireClient();
        ShareHolding holding = owned(me.getId(), holdingId);
        List<ShareInvestorMappingRowRequest> rows = request == null || request.getRows() == null
                ? List.of() : request.getRows();
        List<ShareHoldingInvestor> toSave = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        BigDecimal total = BigDecimal.ZERO;
        int order = 0;
        for (ShareInvestorMappingRowRequest row : rows) {
            if (row == null) {
                continue;
            }
            if (row.getDematAccountId() == null) {
                throw new IllegalArgumentException("Demat Account Number is required");
            }
            ShareDematAccount account = dematAccountRepository
                    .findByIdAndClientId(row.getDematAccountId(), me.getId())
                    .orElseThrow(() -> new IllegalArgumentException("Demat account not found"));
            if (row.getInvestorId() == null) {
                throw new IllegalArgumentException("Investor Name is required");
            }
            ShareDematInvestor investor = dematInvestorRepository
                    .findByIdAndDematAccount_Id(row.getInvestorId(), account.getId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Investor not found in the selected demat account"));
            BigDecimal shares = row.getShares();
            if (shares == null) {
                throw new IllegalArgumentException("Number Of Shares is required");
            }
            if (shares.signum() < 0) {
                throw new IllegalArgumentException("Number Of Shares cannot be negative");
            }
            if (shares.stripTrailingZeros().scale() > 0) {
                throw new IllegalArgumentException("Number Of Shares must be a whole number");
            }
            if (!seen.add(account.getId() + ":" + investor.getId())) {
                throw new IllegalArgumentException(
                        "Each investor can be mapped only once for a demat account ("
                                + investor.getName() + ")");
            }
            total = total.add(shares);
            ShareHoldingInvestor mapping = new ShareHoldingInvestor();
            mapping.setHolding(holding);
            mapping.setDematAccount(account);
            mapping.setInvestor(investor);
            mapping.setShares(shares.setScale(4, RoundingMode.HALF_UP));
            mapping.setHoldingType(holdingType(row.getHoldingType()));
            mapping.setSortOrder(order++);
            toSave.add(mapping);
        }
        if (toSave.isEmpty()) {
            throw new IllegalArgumentException("Add at least one investor mapping");
        }
        BigDecimal balance = nz(holding.getCurrentBalance());
        if (total.compareTo(balance) != 0) {
            throw new IllegalArgumentException("Total Number Of Shares (" + plain(total)
                    + ") must match Current Balance (" + plain(balance) + ")");
        }
        deleteMappings(holdingId);
        holdingInvestorRepository.saveAll(toSave);
        return mappingView(me.getId(), holding);
    }

    /** SHARE_V4 #5: Shares investment vs current value report per investor and date range. */
    @Override
    @Transactional(readOnly = true)
    public InvestmentReportView investmentReport(Long investorId, LocalDate from, LocalDate to) {
        Client me = currentUserService.requireClient();
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("From date cannot be after To date");
        }
        Map<Long, Client> family = FamilyClients.options(me);
        if (investorId != null && !family.containsKey(investorId)) {
            throw new IllegalArgumentException("Investor not found");
        }
        InvestmentReportView view = new InvestmentReportView();
        view.setFrom(from);
        view.setTo(to);
        view.setInvestorId(investorId);
        view.setInvestorName(investorId == null ? "All Investors"
                : FamilyClients.name(family, investorId, null));
        for (Client client : family.values()) {
            ClientOptionView option = new ClientOptionView();
            option.setId(client.getId());
            option.setName(client.getName());
            view.getInvestors().add(option);
        }
        ShareDematAccount defaultAccount = primaryDematAccount(me.getId());
        ShareDematInvestor defaultInvestor = primaryInvestor(defaultAccount);
        Map<String, MarketSharePrice> market = marketPriceMap();
        Map<String, MarketPriceReview> pending = pendingReviewMap(me.getId());
        List<InvestmentReportRowView> rows = new ArrayList<>();
        for (ShareHolding holding :
                holdingRepository.findByClientIdOrderByIsinAscIdAsc(me.getId())) {
            LocalDate date = holding.getCreatedAt() == null ? null
                    : LocalDate.ofInstant(holding.getCreatedAt(), clock.getZone());
            if (!inRange(date, from, to)) {
                continue;
            }
            String marketDescription = descriptionFor(holding.getIsin(), market);
            String label = trimToNull(marketDescription) != null
                    ? marketDescription : holding.getIsin();
            BigDecimal closingPrice = effectivePrice(holding.getIsin(), market, pending);
            List<ShareHoldingInvestor> mappings = holdingInvestorRepository
                    .findByHolding_IdOrderBySortOrderAscIdAsc(holding.getId());
            if (mappings.isEmpty() && defaultAccount != null && defaultInvestor != null) {
                ShareHoldingInvestor fallback = new ShareHoldingInvestor();
                fallback.setHolding(holding);
                fallback.setDematAccount(defaultAccount);
                fallback.setInvestor(defaultInvestor);
                fallback.setShares(nz(holding.getCurrentBalance()));
                mappings = List.of(fallback);
            }
            if (mappings.isEmpty()) {
                if (investorId != null) {
                    continue;
                }
                BigDecimal shares = nz(holding.getCurrentBalance());
                BigDecimal investment = nz(holding.getAvgBuyPrice()).multiply(shares)
                        .setScale(2, RoundingMode.HALF_UP);
                BigDecimal current = nz(closingPrice).multiply(shares)
                        .setScale(2, RoundingMode.HALF_UP);
                rows.add(InvestmentReportCalculator.row(date, label, holding.getIsin(),
                        null, "Unassigned", investment, current));
                continue;
            }
            for (ShareHoldingInvestor mapping : mappings) {
                Long invClientId = mapping.getInvestor() == null ? null
                        : mapping.getInvestor().getClientId();
                if (investorId != null && !investorId.equals(invClientId)) {
                    continue;
                }
                BigDecimal shares = nz(mapping.getShares());
                if (shares.signum() == 0) {
                    continue;
                }
                String fallbackName = mapping.getInvestor() == null ? null
                        : mapping.getInvestor().getName();
                BigDecimal investment = nz(holding.getAvgBuyPrice()).multiply(shares)
                        .setScale(2, RoundingMode.HALF_UP);
                BigDecimal current = nz(closingPrice).multiply(shares)
                        .setScale(2, RoundingMode.HALF_UP);
                rows.add(InvestmentReportCalculator.row(date, label, holding.getIsin(),
                        invClientId, FamilyClients.name(family, invClientId, fallbackName),
                        investment, current));
            }
        }
        rows.sort(Comparator
                .comparing((InvestmentReportRowView r) -> r.getDate(),
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(r -> lower(r.getName()))
                .thenComparing(r -> lower(r.getInvestorName())));
        view.setRows(rows);
        InvestmentReportCalculator.summarize(view);
        return view;
    }

    // ------------------------------------------- SHARE_V6 market price feed --

    @Override
    @Transactional
    public List<MarketPriceRowView> marketPriceFeed() {
        Client me = currentUserService.requireClient();
        cleanupReviews();
        return marketPriceFeedView(me.getId());
    }

    @Override
    @Transactional
    public List<MarketPriceRowView> saveMarketPrices(List<MarketPriceUpdateRequest> requests) {
        Client me = currentUserService.requireClient();
        cleanupReviews();
        if (requests != null) {
            LocalDate today = LocalDate.now(clock);
            Map<String, MarketSharePrice> market = marketPriceMap();
            Map<String, MarketPriceReview> pending = pendingReviewMap(me.getId());
            for (MarketPriceUpdateRequest request : requests) {
                if (request == null) {
                    continue;
                }
                String isin = normalizeIsin(request.getIsin());
                MarketSharePrice marketPrice = market.get(isin);
                if (marketPrice == null) {
                    throw new IllegalArgumentException("Stock not found (" + isin + ")");
                }
                String context = stockLabel(marketPrice.getDescription(), isin);
                BigDecimal price = amount(context, "Market Price", request.getMarketPrice(), true, false);
                MarketPriceReview own = pending.get(isin);
                BigDecimal current = own != null && own.getMarketPrice() != null
                        ? own.getMarketPrice() : marketPrice.getMarketPrice();
                if (current != null && current.compareTo(price) == 0) {
                    continue;
                }
                upsertReview(me.getId(), isin, price, marketPrice.getPriceDate(), today);
            }
        }
        return marketPriceFeedView(me.getId());
    }

    @Override
    @Transactional
    public List<MarketPriceReviewRowView> marketPriceReviewFeed() {
        requireReviewer();
        cleanupReviews();
        return reviewViews();
    }

    @Override
    @Transactional
    public List<MarketPriceReviewRowView> acceptMarketPriceReview(String isin, Long clientId) {
        requireReviewer();
        cleanupReviews();
        String key = normalizeIsin(isin);
        MarketPriceReview review = reviewRepository.findByIsinAndClientId(key, clientId)
                .orElseThrow(() -> new IllegalArgumentException("Review record not found"));
        if (MarketPriceReview.STATUS_PENDING.equals(review.getStatus())) {
            applyAcceptedReview(review);
        }
        return reviewViews();
    }

    @Override
    @Transactional
    public List<MarketPriceReviewRowView> rejectMarketPriceReview(String isin, Long clientId) {
        requireReviewer();
        cleanupReviews();
        String key = normalizeIsin(isin);
        MarketPriceReview review = reviewRepository.findByIsinAndClientId(key, clientId)
                .orElseThrow(() -> new IllegalArgumentException("Review record not found"));
        if (MarketPriceReview.STATUS_PENDING.equals(review.getStatus())) {
            review.setStatus(MarketPriceReview.STATUS_REJECTED);
            reviewRepository.save(review);
        }
        return reviewViews();
    }

    @Override
    @Transactional
    public List<MarketPriceReviewRowView> acceptAllMarketPriceReviews() {
        requireReviewer();
        cleanupReviews();
        for (MarketPriceReview review : reviewRepository
                .findByStatusOrderByNewDateAscIsinAsc(MarketPriceReview.STATUS_PENDING)) {
            applyAcceptedReview(review);
        }
        return reviewViews();
    }

    @Override
    @Transactional
    public List<MarketPriceReviewRowView> rejectAllMarketPriceReviews() {
        requireReviewer();
        cleanupReviews();
        for (MarketPriceReview review : reviewRepository
                .findByStatusOrderByNewDateAscIsinAsc(MarketPriceReview.STATUS_PENDING)) {
            review.setStatus(MarketPriceReview.STATUS_REJECTED);
            reviewRepository.save(review);
        }
        return reviewViews();
    }

    /** SHARE_V6 7: only Supervisor or Admin users can review market prices. */
    private void requireReviewer() {
        if (!currentUserService.isAdmin() && !currentUserService.hasAnyRole("SUPERVISOR")) {
            throw new IllegalArgumentException("Only Supervisor or Admin can review market prices");
        }
    }

    /** SHARE_V6 8: review requests older than 30 days are deleted automatically. */
    private void cleanupReviews() {
        LocalDate cutoff = LocalDate.now(clock).minusDays(REVIEW_RETENTION_DAYS);
        reviewRepository.deleteByNewDateBefore(cutoff);
    }

    private List<MarketPriceRowView> marketPriceFeedView(Long clientId) {
        Map<String, MarketPriceReview> pending = pendingReviewMap(clientId);
        List<MarketSharePrice> prices = new ArrayList<>(marketPriceRepository.findAll());
        prices.sort(Comparator.comparing((MarketSharePrice p) -> lower(p.getDescription()))
                .thenComparing(p -> lower(p.getIsin())));
        List<MarketPriceRowView> rows = new ArrayList<>();
        for (MarketSharePrice price : prices) {
            MarketPriceRowView row = new MarketPriceRowView();
            row.setIsin(price.getIsin());
            row.setDescription(price.getDescription());
            MarketPriceReview review = pending.get(price.getIsin());
            if (review != null) {
                row.setMarketPrice(review.getMarketPrice());
                row.setPending(true);
            } else {
                row.setMarketPrice(price.getMarketPrice());
            }
            rows.add(row);
        }
        return rows;
    }

    private List<MarketPriceReviewRowView> reviewViews() {
        Map<String, MarketSharePrice> market = marketPriceMap();
        List<MarketPriceReviewRowView> rows = new ArrayList<>();
        for (MarketPriceReview review : reviewRepository
                .findByStatusOrderByNewDateAscIsinAsc(MarketPriceReview.STATUS_PENDING)) {
            MarketPriceReviewRowView row = new MarketPriceReviewRowView();
            row.setIsin(review.getIsin());
            row.setClientId(review.getClientId());
            row.setDescription(descriptionFor(review.getIsin(), market));
            row.setMarketPrice(review.getMarketPrice());
            row.setLastUpdateDate(review.getLastUpdateDate());
            row.setNewDate(review.getNewDate());
            rows.add(row);
        }
        rows.sort(Comparator
                .comparing((MarketPriceReviewRowView r) -> lower(r.getDescription()))
                .thenComparing(r -> lower(r.getIsin())));
        return rows;
    }

    private void applyAcceptedReview(MarketPriceReview review) {
        MarketSharePrice market = marketPriceRepository.findById(review.getIsin())
                .orElseGet(() -> {
                    MarketSharePrice created = new MarketSharePrice();
                    created.setIsin(review.getIsin());
                    return created;
                });
        market.setMarketPrice(review.getMarketPrice());
        if (review.getNewDate() != null) {
            market.setPriceDate(review.getNewDate());
        }
        marketPriceRepository.save(market);
        review.setStatus(MarketPriceReview.STATUS_ACCEPTED);
        reviewRepository.save(review);
    }

    private Map<String, MarketSharePrice> marketPriceMap() {
        Map<String, MarketSharePrice> map = new HashMap<>();
        for (MarketSharePrice price : marketPriceRepository.findAll()) {
            if (price.getIsin() != null) {
                map.put(price.getIsin().toUpperCase(Locale.ROOT), price);
            }
        }
        return map;
    }

    private Map<String, MarketPriceReview> pendingReviewMap(Long clientId) {
        Map<String, MarketPriceReview> map = new HashMap<>();
        for (MarketPriceReview review : reviewRepository
                .findByClientIdAndStatus(clientId, MarketPriceReview.STATUS_PENDING)) {
            if (review.getIsin() != null) {
                map.put(review.getIsin().toUpperCase(Locale.ROOT), review);
            }
        }
        return map;
    }

    private static String descriptionFor(String isin, Map<String, MarketSharePrice> market) {
        if (isin == null) {
            return null;
        }
        MarketSharePrice price = market.get(isin.toUpperCase(Locale.ROOT));
        return price == null ? null : price.getDescription();
    }

    /** SHARE_V6 13/14: client pending price first, else the global market price. */
    private static BigDecimal effectivePrice(String isin, Map<String, MarketSharePrice> market,
                                             Map<String, MarketPriceReview> pending) {
        if (isin == null) {
            return ZERO_4;
        }
        String key = isin.toUpperCase(Locale.ROOT);
        MarketPriceReview review = pending.get(key);
        if (review != null && review.getMarketPrice() != null) {
            return review.getMarketPrice();
        }
        MarketSharePrice price = market.get(key);
        return price == null || price.getMarketPrice() == null ? ZERO_4 : price.getMarketPrice();
    }

    private String marketDescription(String isin) {
        if (isin == null) {
            return null;
        }
        return marketPriceRepository.findById(isin.toUpperCase(Locale.ROOT))
                .map(MarketSharePrice::getDescription).orElse(null);
    }

    /**
     * SHARE_V6 3: a new holding adds its ISIN, description and price to the
     * Market Share Price Feed directly. An existing ISIN price change becomes a
     * review request for this client only.
     */
    private void applyHoldingMarketPrice(Long clientId, String isin, String description,
                                         BigDecimal price) {
        MarketSharePrice market = marketPriceRepository.findById(isin).orElse(null);
        LocalDate today = LocalDate.now(clock);
        if (market == null) {
            market = new MarketSharePrice();
            market.setIsin(isin);
            market.setDescription(trimToNull(description));
            market.setMarketPrice(price);
            market.setPriceDate(today);
            marketPriceRepository.save(market);
            return;
        }
        if (trimToNull(market.getDescription()) == null && trimToNull(description) != null) {
            market.setDescription(trimToNull(description));
            marketPriceRepository.save(market);
        }
        MarketPriceReview own = reviewRepository.findByIsinAndClientId(isin, clientId).orElse(null);
        BigDecimal current = own != null
                && MarketPriceReview.STATUS_PENDING.equals(own.getStatus())
                && own.getMarketPrice() != null
                ? own.getMarketPrice() : market.getMarketPrice();
        if (current == null || current.compareTo(price) != 0) {
            upsertReview(clientId, isin, price, market.getPriceDate(), today);
        }
    }

    private void upsertReview(Long clientId, String isin, BigDecimal price,
                              LocalDate lastUpdateDate, LocalDate newDate) {
        MarketPriceReview review = reviewRepository.findByIsinAndClientId(isin, clientId)
                .orElseGet(() -> {
                    MarketPriceReview created = new MarketPriceReview();
                    created.setIsin(isin);
                    created.setClientId(clientId);
                    return created;
                });
        review.setMarketPrice(price);
        review.setLastUpdateDate(lastUpdateDate);
        review.setNewDate(newDate);
        review.setStatus(MarketPriceReview.STATUS_PENDING);
        reviewRepository.save(review);
    }

    /**
     * SHARE_V6 4/11: an accepted CDSL import row adds a new ISIN to the Market
     * Share Price Feed directly, or updates an existing ISIN price only when
     * the CDSL statement date is newer than the recorded price date.
     */
    private void applyImportRowToMarket(ShareImportRow row) {
        String isin = normalizeIsin(row.getIsin());
        BigDecimal price = row.getClosingPrice();
        if (price == null) {
            return;
        }
        LocalDate reportDate = row.getStatementDate() != null
                ? row.getStatementDate() : LocalDate.now(clock);
        MarketSharePrice market = marketPriceRepository.findById(isin).orElse(null);
        if (market == null) {
            market = new MarketSharePrice();
            market.setIsin(isin);
            market.setDescription(trimToNull(row.getDescription()));
            market.setMarketPrice(price);
            market.setPriceDate(reportDate);
            marketPriceRepository.save(market);
            return;
        }
        if (trimToNull(market.getDescription()) == null && trimToNull(row.getDescription()) != null) {
            market.setDescription(trimToNull(row.getDescription()));
        }
        if (market.getPriceDate() == null || reportDate.isAfter(market.getPriceDate())) {
            market.setMarketPrice(price);
            market.setPriceDate(reportDate);
        }
        marketPriceRepository.save(market);
    }

    // ------------------------------------------------------------- helpers --

    /**
     * SHARE_V1 B.f: moves one validated Import Entry Grid record into My Share
     * Holdings as a highlighted INSERT or UPDATE row waiting for review there.
     */
    private void acceptRowIntoHoldings(Long clientId, ShareImportRow row, Instant now) {
        String isin = normalizeIsin(row.getIsin());
        row.setIsin(isin);
        String context = stockLabel(row.getDescription(), isin);
        row.setCurrentBalance(amount(context, "Current Balance", row.getCurrentBalance(), true, true));
        row.setPledgeBalance(amount(context, "Pledge Balance", row.getPledgeBalance(), true, true));
        row.setClosingPrice(amount(context, "Closing Price", row.getClosingPrice(), true, false));
        applyImportRowToMarket(row);
        ShareHolding holding = holdingRepository
                .findByClientIdAndIsin(clientId, isin).orElse(null);
        if (holding == null) {
            holding = new ShareHolding();
            holding.setClient(row.getClient());
            holding.setIsin(isin);
            holding.setCurrentBalance(row.getCurrentBalance());
            holding.setPledgeBalance(row.getPledgeBalance());
            holding.setAvgBuyPrice(ZERO_4);
            holding.setPendingType(PENDING_INSERT);
            holding.setCreatedAt(now);
            holding.setUpdatedAt(now);
            holding = holdingRepository.save(holding);
            applyDefaultMapping(clientId, holding, now);
        } else if (differs(holding, row)) {
            if (PENDING_INSERT.equals(holding.getPendingType())) {
                // still a new stock waiting for review: keep it an INSERT
                holding.setCurrentBalance(row.getCurrentBalance());
                holding.setPledgeBalance(row.getPledgeBalance());
            } else {
                if (!PENDING_UPDATE.equals(holding.getPendingType())) {
                    holding.setPreviousCurrentBalance(holding.getCurrentBalance());
                    holding.setPreviousPledgeBalance(holding.getPledgeBalance());
                }
                holding.setCurrentBalance(row.getCurrentBalance());
                holding.setPledgeBalance(row.getPledgeBalance());
                holding.setPendingType(PENDING_UPDATE);
            }
            holding.setUpdatedAt(now);
            holdingRepository.save(holding);
            applyDefaultMapping(clientId, holding, now);
        }
    }

    private ShareHoldingsView buildView(Long clientId) {
        ShareHoldingsView view = new ShareHoldingsView();
        BigDecimal investment = BigDecimal.ZERO;
        BigDecimal currentValue = BigDecimal.ZERO;
        Map<String, MarketSharePrice> market = marketPriceMap();
        Map<String, MarketPriceReview> pending = pendingReviewMap(clientId);
        // SHARE_V3 1: My Share Holdings grid shows rows in ascending ISIN Description order.
        List<ShareHolding> holdings =
                new ArrayList<>(holdingRepository.findByClientIdOrderByIsinAscIdAsc(clientId));
        holdings.sort(Comparator
                .comparing((ShareHolding h) -> lower(descriptionFor(h.getIsin(), market)))
                .thenComparing(h -> lower(h.getIsin())));
        for (ShareHolding holding : holdings) {
            ShareHoldingRowView row = holdingRow(holding, market, pending);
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

    private ShareHoldingRowView holdingRow(ShareHolding holding,
                                            Map<String, MarketSharePrice> market,
                                            Map<String, MarketPriceReview> pending) {
        ShareHoldingRowView row = new ShareHoldingRowView();
        row.setId(holding.getId());
        row.setIsin(holding.getIsin());
        row.setDescription(descriptionFor(holding.getIsin(), market));
        row.setCurrentBalance(holding.getCurrentBalance());
        row.setPledgeBalance(holding.getPledgeBalance());
        row.setAvgBuyPrice(holding.getAvgBuyPrice());
        BigDecimal closingPrice = effectivePrice(holding.getIsin(), market, pending);
        row.setClosingPrice(closingPrice);
        row.setValue(value(holding.getCurrentBalance(), closingPrice));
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
        // SHARE_V3 1: Import Entry Grid shows rows in ascending ISIN Description order.
        List<ShareImportRow> sorted = new ArrayList<>(rows);
        sorted.sort(Comparator
                .comparing((ShareImportRow r) -> lower(r.getDescription()))
                .thenComparing(r -> lower(r.getIsin())));
        List<ShareImportRowView> views = new ArrayList<>();
        for (ShareImportRow row : sorted) {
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
        return !sameNumber(holding.getCurrentBalance(), row.getCurrentBalance())
                || !sameNumber(holding.getPledgeBalance(), row.getPledgeBalance());
    }

    private static boolean sameNumber(BigDecimal a, BigDecimal b) {
        return nz(a).compareTo(nz(b)) == 0;
    }

    private static void clearPrevious(ShareHolding holding) {
        holding.setPreviousCurrentBalance(null);
        holding.setPreviousPledgeBalance(null);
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

    // ------------------------------------- SHARE_V3 configuration helpers --

    private List<ShareDematAccountView> dematAccountViews(Long clientId) {
        List<ShareDematAccount> accounts =
                new ArrayList<>(dematAccountRepository.findByClientIdOrderByIdAsc(clientId));
        accounts.sort(Comparator
                .comparing((ShareDematAccount a) -> !a.isPrimaryDemat())
                .thenComparing(a -> lower(a.getDematAccountNumber())));
        List<ShareDematAccountView> views = new ArrayList<>();
        for (ShareDematAccount account : accounts) {
            views.add(dematAccountView(account));
        }
        return views;
    }

    private ShareDematAccountView dematAccountView(ShareDematAccount account) {
        ShareDematAccountView view = new ShareDematAccountView();
        view.setId(account.getId());
        view.setBrokerName(account.getBrokerName());
        view.setDematAccountNumber(account.getDematAccountNumber());
        view.setNotes(account.getNotes());
        view.setPrimaryDemat(account.isPrimaryDemat());
        for (ShareDematInvestor investor :
                dematInvestorRepository.findByDematAccount_IdOrderBySortOrderAscIdAsc(account.getId())) {
            ShareDematInvestorView investorView = new ShareDematInvestorView();
            investorView.setId(investor.getId());
            investorView.setClientId(investor.getClientId());
            investorView.setName(investor.getName());
            investorView.setPrimaryInvestor(investor.isPrimaryInvestor());
            view.getInvestors().add(investorView);
        }
        return view;
    }

    private ShareDematAccount primaryDematAccount(Long clientId) {
        List<ShareDematAccount> accounts =
                dematAccountRepository.findByClientIdAndPrimaryDematTrue(clientId);
        return accounts.isEmpty() ? null : accounts.get(0);
    }

    private ShareDematInvestor primaryInvestor(ShareDematAccount account) {
        if (account == null) {
            return null;
        }
        List<ShareDematInvestor> investors =
                dematInvestorRepository.findByDematAccount_IdOrderBySortOrderAscIdAsc(account.getId());
        for (ShareDematInvestor investor : investors) {
            if (investor.isPrimaryInvestor()) {
                return investor;
            }
        }
        return investors.isEmpty() ? null : investors.get(0);
    }

    /**
     * SHARE_V3 c: a holding without a mapping uses the primary demat account
     * and its primary investor by default, with all shares mapped to it.
     */
    private void applyDefaultMapping(Long clientId, ShareHolding holding, Instant now) {
        if (holding == null || holding.getId() == null) {
            return;
        }
        if (!holdingInvestorRepository
                .findByHolding_IdOrderBySortOrderAscIdAsc(holding.getId()).isEmpty()) {
            return;
        }
        ShareDematAccount account = primaryDematAccount(clientId);
        ShareDematInvestor investor = primaryInvestor(account);
        if (account == null || investor == null) {
            return;
        }
        ShareHoldingInvestor mapping = new ShareHoldingInvestor();
        mapping.setHolding(holding);
        mapping.setDematAccount(account);
        mapping.setInvestor(investor);
        mapping.setShares(nz(holding.getCurrentBalance()).setScale(4, RoundingMode.HALF_UP));
        mapping.setHoldingType(HOLDING_TYPE_SECONDARY);
        mapping.setSortOrder(0);
        holdingInvestorRepository.save(mapping);
    }

    private void deleteMappings(Long holdingId) {
        List<ShareHoldingInvestor> existing =
                holdingInvestorRepository.findByHolding_IdOrderBySortOrderAscIdAsc(holdingId);
        if (!existing.isEmpty()) {
            holdingInvestorRepository.deleteAll(existing);
        }
    }

    private ShareInvestorMappingView mappingView(Long clientId, ShareHolding holding) {
        ShareInvestorMappingView view = new ShareInvestorMappingView();
        view.setHoldingId(holding.getId());
        view.setIsin(holding.getIsin());
        view.setDescription(marketDescription(holding.getIsin()));
        view.setCurrentBalance(holding.getCurrentBalance());
        view.setDematAccounts(dematAccountViews(clientId));
        List<ShareHoldingInvestor> saved =
                holdingInvestorRepository.findByHolding_IdOrderBySortOrderAscIdAsc(holding.getId());
        if (saved.isEmpty()) {
            ShareDematAccount account = primaryDematAccount(clientId);
            ShareDematInvestor investor = primaryInvestor(account);
            if (account != null && investor != null) {
                ShareInvestorMappingRowView row = new ShareInvestorMappingRowView();
                row.setDematAccountId(account.getId());
                row.setDematAccountNumber(account.getDematAccountNumber());
                row.setInvestorId(investor.getId());
                row.setInvestorClientId(investor.getClientId());
                row.setInvestorName(investor.getName());
                row.setShares(holding.getCurrentBalance());
                row.setHoldingType(HOLDING_TYPE_SECONDARY);
                view.getRows().add(row);
            }
        } else {
            for (ShareHoldingInvestor mapping : saved) {
                ShareInvestorMappingRowView row = new ShareInvestorMappingRowView();
                row.setDematAccountId(mapping.getDematAccount().getId());
                row.setDematAccountNumber(mapping.getDematAccount().getDematAccountNumber());
                row.setInvestorId(mapping.getInvestor().getId());
                row.setInvestorClientId(mapping.getInvestor().getClientId());
                row.setInvestorName(mapping.getInvestor().getName());
                row.setShares(mapping.getShares());
                row.setHoldingType(holdingType(mapping.getHoldingType()));
                view.getRows().add(row);
            }
        }
        return view;
    }

    private List<ShareDematInvestorRequest> validInvestorRequests(
            ShareDematAccountRequest request, Map<Long, Client> family) {
        List<ShareDematInvestorRequest> investors = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        if (request.getInvestors() != null) {
            for (ShareDematInvestorRequest investor : request.getInvestors()) {
                if (investor == null || investor.getClientId() == null) {
                    continue;
                }
                Client client = FamilyClients.require(family, investor.getClientId());
                if (!seen.add(client.getId())) {
                    throw new IllegalArgumentException("Each investor must be unique");
                }
                investors.add(investor);
            }
        }
        if (investors.isEmpty()) {
            throw new IllegalArgumentException("Investor Name is missing or not entered");
        }
        return investors;
    }

    private static int primaryInvestorIndex(List<ShareDematInvestorRequest> investors) {
        for (int i = 0; i < investors.size(); i++) {
            if (investors.get(i).isPrimaryInvestor()) {
                return i;
            }
        }
        return 0;
    }

    private void demotePrimaryDemats(Long clientId, Long excludeId, Instant now) {
        for (ShareDematAccount other :
                dematAccountRepository.findByClientIdAndPrimaryDematTrue(clientId)) {
            if (excludeId != null && excludeId.equals(other.getId())) {
                continue;
            }
            other.setPrimaryDemat(false);
            other.setUpdatedAt(now);
            dematAccountRepository.save(other);
        }
    }

    private static String investorLabel(ShareDematInvestor investor) {
        String name = investor.getName();
        return name != null && !name.isBlank() ? name : "Unassigned";
    }

    /** SHARE_V5: only two holding types are allowed; null or blank uses Secondary Market. */
    private static String holdingType(String raw) {
        String value = trimToNull(raw);
        if (value == null || HOLDING_TYPE_SECONDARY.equalsIgnoreCase(value)) {
            return HOLDING_TYPE_SECONDARY;
        }
        if (HOLDING_TYPE_PRIMARY.equalsIgnoreCase(value.replace(" (IPO)", "(IPO)"))) {
            return HOLDING_TYPE_PRIMARY;
        }
        throw new IllegalArgumentException(
                "Holding Type must be Primary Market(IPO) or Secondary Market");
    }

    private static boolean inRange(LocalDate date, LocalDate from, LocalDate to) {
        if (date == null) {
            return true;
        }
        if (from != null && date.isBefore(from)) {
            return false;
        }
        return to == null || !date.isAfter(to);
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    private static String plain(BigDecimal value) {
        return nz(value).stripTrailingZeros().toPlainString();
    }
}
