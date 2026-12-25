package com.artech.portfolio.summary.service.impl;

import com.artech.portfolio.apy.entity.ApyAccount;
import com.artech.portfolio.apy.repository.ApyAccountRepository;
import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.client.entity.ClientFamilyMember;
import com.artech.portfolio.fd.entity.FixedDeposit;
import com.artech.portfolio.fd.repository.FixedDepositRepository;
import com.artech.portfolio.nps.repository.NpsAccountRepository;
import com.artech.portfolio.nps.repository.NpsSchemeRepository;
import com.artech.portfolio.nps.repository.NpsValuationLineRepository;
import com.artech.portfolio.nps.repository.NpsValuationRepository;
import com.artech.portfolio.pf.repository.EpfAccountRepository;
import com.artech.portfolio.pf.repository.EpfContributionRepository;
import com.artech.portfolio.pf.repository.EpfRateRepository;
import com.artech.portfolio.pf.repository.PpfAccountRepository;
import com.artech.portfolio.pf.repository.PpfDepositRepository;
import com.artech.portfolio.pf.repository.PpfRateRepository;
import com.artech.portfolio.summary.dto.FixedIncomeWidgetRow;
import com.artech.portfolio.summary.dto.FixedIncomeWidgetView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * WIDGET_V1 - the Fixed Income card: only holdings with a non-zero figure
 * appear, each row carries Invested and Market Value for Self and Family.
 */
class FixedIncomeWidgetTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 20);
    private static final ZoneId ZONE = ZoneId.systemDefault();

    private FixedDepositRepository fds;
    private ApyAccountRepository apys;
    private CurrentUserService currentUserService;
    private FixedIncomeSummaryServiceImpl service;
    private Client me;

    @BeforeEach
    void setUp() {
        fds = mock(FixedDepositRepository.class);
        PpfAccountRepository ppfAccounts = mock(PpfAccountRepository.class);
        PpfDepositRepository ppfDeposits = mock(PpfDepositRepository.class);
        PpfRateRepository ppfRates = mock(PpfRateRepository.class);
        EpfAccountRepository epfAccounts = mock(EpfAccountRepository.class);
        EpfContributionRepository epfContribs = mock(EpfContributionRepository.class);
        EpfRateRepository epfRates = mock(EpfRateRepository.class);
        apys = mock(ApyAccountRepository.class);
        NpsAccountRepository npsAccounts = mock(NpsAccountRepository.class);
        NpsSchemeRepository npsSchemes = mock(NpsSchemeRepository.class);
        NpsValuationRepository npsValuations = mock(NpsValuationRepository.class);
        NpsValuationLineRepository npsLines = mock(NpsValuationLineRepository.class);
        currentUserService = mock(CurrentUserService.class);

        when(fds.findByClientIdIn(anyCollection())).thenReturn(List.of());
        when(ppfAccounts.findByClientIdInOrderByIdAsc(anyCollection())).thenReturn(List.of());
        when(epfAccounts.findByClientIdInOrderByIdAsc(anyCollection())).thenReturn(List.of());
        when(apys.findByClientIdInOrderByIdAsc(anyCollection())).thenReturn(List.of());
        when(npsAccounts.findByClientIdInOrderByIdAsc(anyCollection())).thenReturn(List.of());

        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZONE).toInstant(), ZONE);
        service = new FixedIncomeSummaryServiceImpl(fds, ppfAccounts, ppfDeposits, ppfRates,
                epfAccounts, epfContribs, epfRates, apys, npsAccounts, npsSchemes,
                npsValuations, npsLines, currentUserService, clock);

        me = new Client();
        me.setId(1L);
        me.setName("Ramesh Kumar");
        me.setFamilyMembers(new ArrayList<>());
        when(currentUserService.currentClient()).thenReturn(me);
    }

    @Test
    void skipsEveryHoldingWithZeroInvestmentAndZeroMarketValue() {
        FixedIncomeWidgetView view = service.getFixedIncomeWidget();

        assertEquals(TODAY, view.getAsOf());
        assertTrue(view.getRows().isEmpty());
    }

    @Test
    void termDepositShowsInvestedAndAccruedValueAsOfToday() {
        FixedDeposit fd = new FixedDeposit();
        fd.setDepositAmount(10000);
        fd.setInterestRate(10);
        fd.setStatus("ACTIVE");
        fd.setDepositDate(LocalDate.of(2025, 10, 20));
        fd.setMaturityDate(LocalDate.of(2030, 10, 20));
        when(fds.findByClientIdIn(List.of(1L))).thenReturn(List.of(fd));

        FixedIncomeWidgetView view = service.getFixedIncomeWidget();

        assertEquals(1, view.getRows().size());
        FixedIncomeWidgetRow row = view.getRows().get(0);
        assertEquals("Term Deposit", row.getLabel());
        assertEquals(10000, row.getSelfInvestment(), 0.001);
        // 10000 * (1 + 10/400)^4 for one full year
        assertEquals(11038.13, row.getSelfMarketValue(), 0.01);
        assertEquals(row.getSelfInvestment(), row.getFamilyInvestment(), 0.001);
        assertEquals(10000, view.getTotalSelfInvestment(), 0.001);
        assertEquals(11038.13, view.getTotalSelfMarketValue(), 0.01);
        assertEquals(10000, view.getTotalFamilyInvestment(), 0.001);
        assertEquals(11038.13, view.getTotalFamilyMarketValue(), 0.01);
    }

    @Test
    void familyColumnAddsTheHoldingsOfAssociatedMembers() {
        Client member = new Client();
        member.setId(2L);
        ClientFamilyMember link = new ClientFamilyMember();
        link.setMember(member);
        me.setFamilyMembers(new ArrayList<>(List.of(link)));

        FixedDeposit mine = new FixedDeposit();
        mine.setDepositAmount(10000);
        mine.setInterestRate(0);
        mine.setStatus("ACTIVE");
        mine.setDepositDate(LocalDate.of(2026, 10, 20));
        mine.setMaturityDate(LocalDate.of(2028, 10, 20));
        when(fds.findByClientIdIn(List.of(1L))).thenReturn(List.of(mine));
        when(fds.findByClientIdIn(List.of(1L, 2L))).thenReturn(List.of(mine, closed(50000)));

        ApyAccount memberApy = new ApyAccount();
        memberApy.setId(9L);
        memberApy.setContributionAmount(1000);
        memberApy.setPeriodicity("MONTHLY");
        memberApy.setInterestRate(0);
        memberApy.setContributionStartDate(LocalDate.of(2026, 10, 20));
        when(apys.findByClientIdInOrderByIdAsc(List.of(1L))).thenReturn(List.of());
        when(apys.findByClientIdInOrderByIdAsc(List.of(1L, 2L))).thenReturn(List.of(memberApy));

        FixedIncomeWidgetView view = service.getFixedIncomeWidget();

        List<String> labels = view.getRows().stream()
                .map(FixedIncomeWidgetRow::getLabel).toList();
        assertEquals(List.of("Term Deposit", "APY"), labels);

        FixedIncomeWidgetRow deposit = view.getRows().get(0);
        assertEquals(10000, deposit.getSelfInvestment(), 0.001);
        assertEquals(10000, deposit.getFamilyInvestment(), 0.001,
                "closed deposits are not counted for the member");
        assertEquals(10000, deposit.getFamilyMarketValue(), 0.001);

        FixedIncomeWidgetRow apy = view.getRows().get(1);
        assertEquals(0, apy.getSelfInvestment(), 0.001);
        assertEquals(1000, apy.getFamilyInvestment(), 0.001);
        assertEquals(1000, apy.getFamilyMarketValue(), 0.001);

        assertEquals(10000, view.getTotalSelfInvestment(), 0.001);
        assertEquals(11000, view.getTotalFamilyInvestment(), 0.001);
        assertEquals(11000, view.getTotalFamilyMarketValue(), 0.001);
    }

    private static FixedDeposit closed(double amount) {
        FixedDeposit fd = new FixedDeposit();
        fd.setDepositAmount(amount);
        fd.setStatus("CLOSED");
        fd.setDepositDate(LocalDate.of(2024, 10, 20));
        fd.setMaturityDate(LocalDate.of(2026, 10, 20));
        return fd;
    }
}
