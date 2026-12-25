package com.artech.portfolio.summary.service.impl;

import com.artech.portfolio.apy.entity.ApyAccount;
import com.artech.portfolio.apy.repository.ApyAccountRepository;
import com.artech.portfolio.apy.util.ApyCalculator;
import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.client.entity.ClientFamilyMember;
import com.artech.portfolio.fd.entity.FixedDeposit;
import com.artech.portfolio.fd.repository.FixedDepositRepository;
import com.artech.portfolio.fd.util.FdCalculator;
import com.artech.portfolio.fd.util.FdConstants;
import com.artech.portfolio.nps.entity.NpsAccount;
import com.artech.portfolio.nps.entity.NpsScheme;
import com.artech.portfolio.nps.entity.NpsValuation;
import com.artech.portfolio.nps.entity.NpsValuationLine;
import com.artech.portfolio.nps.repository.NpsAccountRepository;
import com.artech.portfolio.nps.repository.NpsSchemeRepository;
import com.artech.portfolio.nps.repository.NpsValuationLineRepository;
import com.artech.portfolio.nps.repository.NpsValuationRepository;
import com.artech.portfolio.nps.util.NpsCalculator;
import com.artech.portfolio.pf.dto.EpfReport;
import com.artech.portfolio.pf.dto.PpfReport;
import com.artech.portfolio.pf.entity.EpfAccount;
import com.artech.portfolio.pf.entity.EpfContribution;
import com.artech.portfolio.pf.entity.PpfAccount;
import com.artech.portfolio.pf.entity.PpfDeposit;
import com.artech.portfolio.pf.repository.EpfAccountRepository;
import com.artech.portfolio.pf.repository.EpfContributionRepository;
import com.artech.portfolio.pf.repository.EpfRateRepository;
import com.artech.portfolio.pf.repository.PpfAccountRepository;
import com.artech.portfolio.pf.repository.PpfDepositRepository;
import com.artech.portfolio.pf.repository.PpfRateRepository;
import com.artech.portfolio.pf.util.EpfCalculator;
import com.artech.portfolio.pf.util.PfConstants;
import com.artech.portfolio.pf.util.PfFinancialYear;
import com.artech.portfolio.pf.util.PpfCalculator;
import com.artech.portfolio.summary.dto.FixedIncomeWidgetRow;
import com.artech.portfolio.summary.dto.FixedIncomeWidgetView;
import com.artech.portfolio.summary.service.FixedIncomeSummaryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * WIDGET_V1: the Fixed Income card on the dashboard.
 *
 * <p>Self = the signed-in client; Family = the client plus every associated
 * family member (same scope as the Bonds card). For each holding the card
 * shows what is invested and the current market value as of today. A holding
 * with zero investment and zero market value in both columns is left out.</p>
 */
@Service
public class FixedIncomeSummaryServiceImpl implements FixedIncomeSummaryService {

    static final String ROW_TERM_DEPOSIT = "Term Deposit";
    static final String ROW_PPF = "PPF";
    static final String ROW_EPF = "EPF";
    static final String ROW_APY = "APY";
    static final String ROW_NPS = "NPS";

    private final FixedDepositRepository fixedDepositRepository;
    private final PpfAccountRepository ppfAccountRepository;
    private final PpfDepositRepository ppfDepositRepository;
    private final PpfRateRepository ppfRateRepository;
    private final EpfAccountRepository epfAccountRepository;
    private final EpfContributionRepository epfContributionRepository;
    private final EpfRateRepository epfRateRepository;
    private final ApyAccountRepository apyAccountRepository;
    private final NpsAccountRepository npsAccountRepository;
    private final NpsSchemeRepository npsSchemeRepository;
    private final NpsValuationRepository npsValuationRepository;
    private final NpsValuationLineRepository npsValuationLineRepository;
    private final CurrentUserService currentUserService;
    private final Clock clock;

    public FixedIncomeSummaryServiceImpl(FixedDepositRepository fixedDepositRepository,
                                         PpfAccountRepository ppfAccountRepository,
                                         PpfDepositRepository ppfDepositRepository,
                                         PpfRateRepository ppfRateRepository,
                                         EpfAccountRepository epfAccountRepository,
                                         EpfContributionRepository epfContributionRepository,
                                         EpfRateRepository epfRateRepository,
                                         ApyAccountRepository apyAccountRepository,
                                         NpsAccountRepository npsAccountRepository,
                                         NpsSchemeRepository npsSchemeRepository,
                                         NpsValuationRepository npsValuationRepository,
                                         NpsValuationLineRepository npsValuationLineRepository,
                                         CurrentUserService currentUserService,
                                         Clock clock) {
        this.fixedDepositRepository = fixedDepositRepository;
        this.ppfAccountRepository = ppfAccountRepository;
        this.ppfDepositRepository = ppfDepositRepository;
        this.ppfRateRepository = ppfRateRepository;
        this.epfAccountRepository = epfAccountRepository;
        this.epfContributionRepository = epfContributionRepository;
        this.epfRateRepository = epfRateRepository;
        this.apyAccountRepository = apyAccountRepository;
        this.npsAccountRepository = npsAccountRepository;
        this.npsSchemeRepository = npsSchemeRepository;
        this.npsValuationRepository = npsValuationRepository;
        this.npsValuationLineRepository = npsValuationLineRepository;
        this.currentUserService = currentUserService;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public FixedIncomeWidgetView getFixedIncomeWidget() {
        Client me = currentUserService.currentClient();
        if (me == null || me.getId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        LocalDate today = LocalDate.now(clock);

        List<Long> selfIds = List.of(me.getId());
        List<Long> familyIds = familyScope(me);

        FixedIncomeWidgetView view = new FixedIncomeWidgetView();
        view.setAsOf(today);

        addIfVisible(view, ROW_TERM_DEPOSIT, "TERM_DEPOSIT",
                termDeposit(selfIds, today), termDeposit(familyIds, today));
        addIfVisible(view, ROW_PPF, "PPF",
                ppf(selfIds, today), ppf(familyIds, today));
        addIfVisible(view, ROW_EPF, "EPF",
                epf(selfIds, today), epf(familyIds, today));
        addIfVisible(view, ROW_APY, "APY",
                apy(selfIds, today), apy(familyIds, today));
        addIfVisible(view, ROW_NPS, "NPS",
                nps(selfIds, today), nps(familyIds, today));

        // Total Investment and Return row: sum over every visible holding.
        double totalSelfInvestment = 0;
        double totalSelfMarketValue = 0;
        double totalFamilyInvestment = 0;
        double totalFamilyMarketValue = 0;
        for (FixedIncomeWidgetRow row : view.getRows()) {
            totalSelfInvestment += row.getSelfInvestment();
            totalSelfMarketValue += row.getSelfMarketValue();
            totalFamilyInvestment += row.getFamilyInvestment();
            totalFamilyMarketValue += row.getFamilyMarketValue();
        }
        view.setTotalSelfInvestment(round2(totalSelfInvestment));
        view.setTotalSelfMarketValue(round2(totalSelfMarketValue));
        view.setTotalFamilyInvestment(round2(totalFamilyInvestment));
        view.setTotalFamilyMarketValue(round2(totalFamilyMarketValue));
        return view;
    }

    /** WIDGET_V1 #3/#4: skip a holding with zero investment and zero value everywhere. */
    private static void addIfVisible(FixedIncomeWidgetView view, String label, String key,
                                     Totals self, Totals family) {
        boolean empty = isZero(self.investment()) && isZero(self.marketValue())
                && isZero(family.investment()) && isZero(family.marketValue());
        if (empty) {
            return;
        }
        FixedIncomeWidgetRow row = new FixedIncomeWidgetRow();
        row.setLabel(label);
        row.setKey(key);
        row.setSelfInvestment(self.investment());
        row.setSelfMarketValue(self.marketValue());
        row.setFamilyInvestment(family.investment());
        row.setFamilyMarketValue(family.marketValue());
        view.getRows().add(row);
    }

    private static boolean isZero(double value) {
        return Math.abs(value) < 0.005;
    }

    /** Self plus every associated family member, de-duplicated (same as Bonds card). */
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

    /** Totals over a list of client ids. */
    private record Totals(double investment, double marketValue) {
    }

    private static Totals add(Totals a, Totals b) {
        return new Totals(round2(a.investment() + b.investment()),
                round2(a.marketValue() + b.marketValue()));
    }

    // ------------------------------------------------------- Term Deposit --

    private Totals termDeposit(List<Long> clientIds, LocalDate today) {
        Totals total = new Totals(0, 0);
        for (FixedDeposit fd : fixedDepositRepository.findByClientIdIn(clientIds)) {
            if (FdConstants.STATUS_CLOSED.equalsIgnoreCase(fd.getStatus())) {
                continue;
            }
            double invested = fd.getDepositAmount();
            LocalDate valueDate = today;
            if (fd.getMaturityDate() != null && fd.getMaturityDate().isBefore(today)) {
                valueDate = fd.getMaturityDate(); // matured: value stays at maturity amount
            }
            double value = invested;
            if (fd.getDepositDate() != null && !valueDate.isBefore(fd.getDepositDate())) {
                value = FdCalculator.maturityAmount(invested, fd.getInterestRate(),
                        fd.getDepositDate(), valueDate);
            }
            total = add(total, new Totals(round2(invested), round2(value)));
        }
        return total;
    }

    // ---------------------------------------------------------------- PPF --

    private Totals ppf(List<Long> clientIds, LocalDate today) {
        Totals total = new Totals(0, 0);
        for (PpfAccount account : ppfAccountRepository.findByClientIdInOrderByIdAsc(clientIds)) {
            Long id = account.getId();
            List<PpfDeposit> deposits =
                    ppfDepositRepository.findByAccount_IdOrderByDepositDateDesc(id);
            PpfReport report = PpfCalculator.report(account, deposits,
                    ppfRateRepository.findByAccount_IdOrderByEffectiveDateDesc(id),
                    PfFinancialYear.longLabel(today), today);
            double deposited = deposits.stream().mapToDouble(PpfDeposit::getAmount).sum();
            double invested = round2(account.getOpeningBalance() + deposited);
            total = add(total, new Totals(invested, round2(report.getClosingBalance())));
        }
        return total;
    }

    // ---------------------------------------------------------------- EPF --

    private Totals epf(List<Long> clientIds, LocalDate today) {
        Totals total = new Totals(0, 0);
        for (EpfAccount account : epfAccountRepository.findByClientIdInOrderByIdAsc(clientIds)) {
            Long id = account.getId();
            List<EpfContribution> rows =
                    epfContributionRepository.findByAccount_IdOrderByContributionDateDesc(id);
            double invested = account.getOpeningBalance();
            for (EpfContribution row : rows) {
                invested += PfConstants.EPF_WITHDRAWAL.equals(EpfCalculator.transactionType(row))
                        ? -row.getTotal() : row.getTotal();
            }
            EpfReport report = EpfCalculator.report(account, rows,
                    epfRateRepository.findByAccount_IdOrderByEffectiveDateDesc(id),
                    PfFinancialYear.longLabel(today), today);
            total = add(total, new Totals(round2(invested),
                    round2(report.getTotalClosing())));
        }
        return total;
    }

    // ---------------------------------------------------------------- APY --

    private Totals apy(List<Long> clientIds, LocalDate today) {
        Totals total = new Totals(0, 0);
        for (ApyAccount account : apyAccountRepository.findByClientIdInOrderByIdAsc(clientIds)) {
            var report = ApyCalculator.report(account, null, null, null, today);
            total = add(total, new Totals(round2(report.getTotalContribution()),
                    round2(report.getCurrentValue())));
        }
        return total;
    }

    // ---------------------------------------------------------------- NPS --

    private Totals nps(List<Long> clientIds, LocalDate today) {
        Totals total = new Totals(0, 0);
        for (NpsAccount account : npsAccountRepository.findByClientIdInOrderByIdAsc(clientIds)) {
            Long id = account.getId();
            List<NpsScheme> schemes =
                    npsSchemeRepository.findByAccount_IdOrderBySortOrderAscIdAsc(id);
            List<NpsCalculator.Snapshot> snapshots = snapshots(id);
            var report = NpsCalculator.report(account, schemes, snapshots, today, null, today);
            total = add(total, new Totals(round2(report.getTotalContribution()),
                    round2(report.getCurrentValue())));
        }
        return total;
    }

    private List<NpsCalculator.Snapshot> snapshots(Long accountId) {
        Map<Long, List<NpsValuationLine>> linesByValuation = new HashMap<>();
        for (NpsValuationLine line :
                npsValuationLineRepository.findByValuation_Account_Id(accountId)) {
            linesByValuation.computeIfAbsent(line.getValuation().getId(),
                    key -> new ArrayList<>()).add(line);
        }
        List<NpsCalculator.Snapshot> snapshots = new ArrayList<>();
        for (NpsValuation valuation :
                npsValuationRepository.findByAccount_IdOrderByValuationDateDescIdDesc(accountId)) {
            NpsCalculator.Snapshot snapshot = new NpsCalculator.Snapshot();
            snapshot.setDate(valuation.getValuationDate());
            snapshot.setTotalContribution(valuation.getTotalContribution());
            for (NpsValuationLine line : linesByValuation.getOrDefault(
                    valuation.getId(), List.of())) {
                NpsCalculator.Line lineData = new NpsCalculator.Line();
                lineData.setSchemeId(line.getSchemeId());
                lineData.setUnits(line.getUnits());
                lineData.setNav(line.getNav());
                snapshot.getLines().add(lineData);
            }
            snapshots.add(snapshot);
        }
        return snapshots;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
