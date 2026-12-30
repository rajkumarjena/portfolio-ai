package com.artech.portfolio.summary.service.impl;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.client.entity.ClientFamilyMember;
import com.artech.portfolio.smallcase.dto.SmallcaseReportView;
import com.artech.portfolio.smallcase.entity.Smallcase;
import com.artech.portfolio.smallcase.entity.SmallcaseInvestor;
import com.artech.portfolio.smallcase.entity.SmallcaseTransaction;
import com.artech.portfolio.smallcase.repository.SmallcaseInvestorRepository;
import com.artech.portfolio.smallcase.repository.SmallcaseRepository;
import com.artech.portfolio.smallcase.repository.SmallcaseTransactionRepository;
import com.artech.portfolio.smallcase.util.SmallcaseCalculator;
import com.artech.portfolio.share.entity.MarketPriceReview;
import com.artech.portfolio.share.entity.MarketSharePrice;
import com.artech.portfolio.share.entity.ShareHolding;
import com.artech.portfolio.share.repository.MarketPriceReviewRepository;
import com.artech.portfolio.share.repository.MarketSharePriceRepository;
import com.artech.portfolio.share.repository.ShareHoldingRepository;
import com.artech.portfolio.summary.dto.SmallcaseWidgetRow;
import com.artech.portfolio.summary.dto.SmallcaseWidgetView;
import com.artech.portfolio.summary.service.SmallcaseSummaryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * SC_V4 #4: the Smallcase card on the dashboard.
 *
 * <p>Self = the signed-in client; Family = the client plus every associated
 * family member (same scope as the other cards). One row per scheme name with
 * Current Invest and Current Value per column:</p>
 * <ul>
 *   <li>Current Invest = sum of Amount of all non-deleted transactions of the
 *       scheme whose investor name is not null or empty;</li>
 *   <li>Current Value = the scheme header Current Value (Current Investment
 *       plus Current Returns), the same value the report page shows.</li>
 * </ul>
 */
@Service
public class SmallcaseSummaryServiceImpl implements SmallcaseSummaryService {

    private final SmallcaseRepository smallcaseRepository;
    private final SmallcaseInvestorRepository investorRepository;
    private final SmallcaseTransactionRepository transactionRepository;
    private final ShareHoldingRepository shareHoldingRepository;
    private final MarketSharePriceRepository marketPriceRepository;
    private final MarketPriceReviewRepository marketPriceReviewRepository;
    private final CurrentUserService currentUserService;
    private final Clock clock;

    public SmallcaseSummaryServiceImpl(SmallcaseRepository smallcaseRepository,
                                       SmallcaseInvestorRepository investorRepository,
                                       SmallcaseTransactionRepository transactionRepository,
                                       ShareHoldingRepository shareHoldingRepository,
                                       MarketSharePriceRepository marketPriceRepository,
                                       MarketPriceReviewRepository marketPriceReviewRepository,
                                       CurrentUserService currentUserService,
                                       Clock clock) {
        this.smallcaseRepository = smallcaseRepository;
        this.investorRepository = investorRepository;
        this.transactionRepository = transactionRepository;
        this.shareHoldingRepository = shareHoldingRepository;
        this.marketPriceRepository = marketPriceRepository;
        this.marketPriceReviewRepository = marketPriceReviewRepository;
        this.currentUserService = currentUserService;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public SmallcaseWidgetView getSmallcaseWidget() {
        Client me = currentUserService.currentClient();
        if (me == null || me.getId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        LocalDate today = LocalDate.now(clock);

        SmallcaseWidgetView view = new SmallcaseWidgetView();
        view.setAsOf(today);

        Map<String, SmallcaseWidgetRow> byName = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        List<Long> selfIds = List.of(me.getId());
        List<Long> familyIds = familyScope(me);

        for (Smallcase smallcase : smallcaseRepository.findByClientIdIn(familyIds)) {
            String name = smallcase.getName() == null ? "" : smallcase.getName().trim();
            if (name.isEmpty()) {
                continue;
            }
            SmallcaseWidgetRow row = byName.computeIfAbsent(name, key -> {
                SmallcaseWidgetRow created = new SmallcaseWidgetRow();
                created.setLabel(name);
                return created;
            });
            BigDecimal investment = currentInvest(smallcase.getId());
            BigDecimal value = currentValue(smallcase, today);
            boolean self = smallcase.getClient() != null
                    && smallcase.getClient().getId() != null
                    && selfIds.contains(smallcase.getClient().getId());
            if (self) {
                row.setSelfInvestment(round2(row.getSelfInvestment() + investment.doubleValue()));
                row.setSelfCurrentValue(round2(row.getSelfCurrentValue() + value.doubleValue()));
            }
            row.setFamilyInvestment(round2(row.getFamilyInvestment() + investment.doubleValue()));
            row.setFamilyCurrentValue(round2(row.getFamilyCurrentValue() + value.doubleValue()));
        }

        List<SmallcaseWidgetRow> rows = new ArrayList<>();
        for (SmallcaseWidgetRow row : byName.values()) {
            // Hide a scheme that has no investment and no current value in both
            // columns (same rule as the Fixed Income card).
            if (isZero(row.getSelfInvestment()) && isZero(row.getSelfCurrentValue())
                    && isZero(row.getFamilyInvestment()) && isZero(row.getFamilyCurrentValue())) {
                continue;
            }
            rows.add(row);
            view.setTotalSelfInvestment(round2(view.getTotalSelfInvestment() + row.getSelfInvestment()));
            view.setTotalSelfCurrentValue(round2(view.getTotalSelfCurrentValue()
                    + row.getSelfCurrentValue()));
            view.setTotalFamilyInvestment(round2(view.getTotalFamilyInvestment()
                    + row.getFamilyInvestment()));
            view.setTotalFamilyCurrentValue(round2(view.getTotalFamilyCurrentValue()
                    + row.getFamilyCurrentValue()));
        }

        // Share Holding row: Investment = sum of AVG Buy Price x Current Balance,
        // Current Value = sum of Current Balance x Closing Price, for Self and
        // for the whole family scope (mirrors the My Share Holdings totals).
        double[] selfShares = shareTotals(me.getId());
        double famInv = 0.0;
        double famVal = 0.0;
        for (Long id : familyIds) {
            double[] r = shareTotals(id);
            famInv += r[0];
            famVal += r[1];
        }
        if (!(isZero(selfShares[0]) && isZero(selfShares[1])
                && isZero(famInv) && isZero(famVal))) {
            SmallcaseWidgetRow shareRow = new SmallcaseWidgetRow();
            shareRow.setLabel("Share Holding");
            shareRow.setSelfInvestment(round2(selfShares[0]));
            shareRow.setSelfCurrentValue(round2(selfShares[1]));
            shareRow.setFamilyInvestment(round2(famInv));
            shareRow.setFamilyCurrentValue(round2(famVal));
            rows.add(shareRow);
            view.setTotalSelfInvestment(round2(view.getTotalSelfInvestment() + shareRow.getSelfInvestment()));
            view.setTotalSelfCurrentValue(round2(view.getTotalSelfCurrentValue()
                    + shareRow.getSelfCurrentValue()));
            view.setTotalFamilyInvestment(round2(view.getTotalFamilyInvestment()
                    + shareRow.getFamilyInvestment()));
            view.setTotalFamilyCurrentValue(round2(view.getTotalFamilyCurrentValue()
                    + shareRow.getFamilyCurrentValue()));
        }

        view.getRows().addAll(rows);
        return view;
    }

    /** SC_V4 #4.b: sum of Amount where the investor name is not null or empty. */
    private BigDecimal currentInvest(Long smallcaseId) {
        BigDecimal total = BigDecimal.ZERO;
        for (SmallcaseTransaction tx :
                transactionRepository.findBySmallcase_IdAndDeletedFalseOrderByInvestmentDateAscIdAsc(
                        smallcaseId)) {
            SmallcaseInvestor investor = tx.getInvestor();
            if (investor == null || investor.getName() == null
                    || investor.getName().isBlank()) {
                continue;
            }
            if (tx.getMoneyPutIn() != null) {
                total = total.add(tx.getMoneyPutIn());
            }
        }
        return total;
    }

    /** SC_V4 #4.c: Current Value from the scheme header. */
    private BigDecimal currentValue(Smallcase smallcase, LocalDate today) {
        SmallcaseReportView report = SmallcaseCalculator.build(smallcase.getId(), smallcase.getName(),
                investorRepository.findBySmallcase_IdOrderBySortOrderAscIdAsc(smallcase.getId()),
                transactionRepository
                        .findBySmallcase_IdAndDeletedFalseOrderByInvestmentDateAscIdAsc(
                                smallcase.getId()),
                smallcase.getRealizedReturns(), smallcase.getCurrentReturns(), today);
        return report.getHeader() == null || report.getHeader().getCurrentValue() == null
                ? BigDecimal.ZERO : report.getHeader().getCurrentValue();
    }

    /**
     * Share Holding totals for one client: [investment, current value].
     * SHARE_V6: Closing Price comes from the Market Share Price Feed, joined
     * with that client's pending Review Market Price Feed price.
     */
    private double[] shareTotals(Long clientId) {
        BigDecimal investment = BigDecimal.ZERO;
        BigDecimal currentValue = BigDecimal.ZERO;
        Map<String, BigDecimal> prices = new HashMap<>();
        for (MarketSharePrice price : marketPriceRepository.findAll()) {
            if (price.getIsin() != null) {
                prices.put(price.getIsin().toUpperCase(Locale.ROOT), price.getMarketPrice());
            }
        }
        for (MarketPriceReview review : marketPriceReviewRepository
                .findByClientIdAndStatus(clientId, MarketPriceReview.STATUS_PENDING)) {
            if (review.getIsin() != null && review.getMarketPrice() != null) {
                prices.put(review.getIsin().toUpperCase(Locale.ROOT), review.getMarketPrice());
            }
        }
        for (ShareHolding holding : shareHoldingRepository.findByClientIdOrderByIsinAscIdAsc(clientId)) {
            BigDecimal balance = holding.getCurrentBalance() == null
                    ? BigDecimal.ZERO : holding.getCurrentBalance();
            BigDecimal avg = holding.getAvgBuyPrice() == null
                    ? BigDecimal.ZERO : holding.getAvgBuyPrice();
            BigDecimal closing = holding.getIsin() == null
                    ? null : prices.get(holding.getIsin().toUpperCase(Locale.ROOT));
            if (closing == null) {
                closing = BigDecimal.ZERO;
            }
            investment = investment.add(avg.multiply(balance));
            currentValue = currentValue.add(balance.multiply(closing));
        }
        return new double[] {investment.doubleValue(), currentValue.doubleValue()};
    }

    private static List<Long> familyScope(Client me) {
        List<Long> ids = new ArrayList<>();
        ids.add(me.getId());
        if (me.getFamilyMembers() != null) {
            for (ClientFamilyMember link : me.getFamilyMembers()) {
                Long memberId = link.getMember() == null ? null : link.getMember().getId();
                if (memberId != null && !ids.contains(memberId)) {
                    ids.add(memberId);
                }
            }
        }
        return ids;
    }

    private static boolean isZero(double value) {
        return Math.abs(value) < 0.005;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
