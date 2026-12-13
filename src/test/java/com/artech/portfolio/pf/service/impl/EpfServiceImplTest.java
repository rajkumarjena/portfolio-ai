package com.artech.portfolio.pf.service.impl;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.pf.dto.EpfSyncResult;
import com.artech.portfolio.pf.dto.EpfView;
import com.artech.portfolio.pf.entity.EpfAccount;
import com.artech.portfolio.pf.entity.EpfContribution;
import com.artech.portfolio.pf.repository.EpfAccountRepository;
import com.artech.portfolio.pf.repository.EpfContributionRepository;
import com.artech.portfolio.pf.repository.EpfRateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * FIX_INCOME_V2: the EPF totals split contributions, transfer-ins and
 * withdrawals, and a withdrawal can never cross the passbook balance.
 */
class EpfServiceImplTest {

    private EpfContributionRepository contributionRepository;
    private EpfServiceImpl service;

    @BeforeEach
    void setUp() {
        EpfAccountRepository accountRepository = mock(EpfAccountRepository.class);
        contributionRepository = mock(EpfContributionRepository.class);
        EpfRateRepository rateRepository = mock(EpfRateRepository.class);
        CurrentUserService currentUserService = mock(CurrentUserService.class);
        service = new EpfServiceImpl(accountRepository, contributionRepository,
                rateRepository, currentUserService);

        Client me = new Client();
        me.setId(4L);
        me.setName("RAJ KUMAR JENA");
        when(currentUserService.requireClient()).thenReturn(me);

        EpfAccount account = new EpfAccount();
        account.setId(2L);
        account.setClient(me);
        account.setUan("100200300400");
        account.setOpeningDate(LocalDate.of(2026, 3, 31));
        account.setOpeningEmployeeBalance(50000);
        account.setOpeningEmployerBalance(30000);
        when(accountRepository.findByClientIdOrderByIdAsc(4L))
                .thenReturn(List.of(account));
    }

    @Test
    void viewKeepsContributionsTransfersAndWithdrawalsApart() {
        when(contributionRepository.findByAccount_IdOrderByContributionDateDesc(2L))
                .thenReturn(List.of(
                        row(LocalDate.of(2026, 11, 1), "WITHDRAWAL", 200, 100, 0),
                        row(LocalDate.of(2026, 7, 10), "TRANSFER_IN", 1000, 500, 0),
                        row(LocalDate.of(2026, 5, 1), "CONTRIBUTION", 1800, 1800, 500)));

        EpfView view = service.getView();

        assertTrue(view.isConfigured());
        assertEquals("RAJ KUMAR JENA", view.getMemberName());
        assertEquals(80000, view.getOpeningBalance(), 0.001);
        assertEquals(1800, view.getEmployeeShareTotal(), 0.001);
        assertEquals(1800, view.getEmployerShareTotal(), 0.001);
        assertEquals(500, view.getVpfTotal(), 0.001);
        assertEquals(1500, view.getTransferInTotal(), 0.001);
        assertEquals(300, view.getWithdrawalTotal(), 0.001);
        assertEquals(4100, view.getContributionTotal(), 0.001);
        assertEquals(3, view.getContributions().size());
    }

    @Test
    void aWithdrawalCannotCrossThePassbookBalance() {
        when(contributionRepository.findByAccount_IdOrderByContributionDateDesc(2L))
                .thenReturn(List.of());

        EpfContribution request = row(LocalDate.of(2026, 11, 1), "WITHDRAWAL", 70000, 20000, 0);

        RuntimeException error = assertThrows(RuntimeException.class,
                () -> service.addContribution(request));
        assertTrue(error.getMessage().contains("cannot be more than the EPF balance"));
    }

    @Test
    void unknownTransactionTypesAreSavedAsContributions() {
        when(contributionRepository.findByAccount_IdOrderByContributionDateDesc(2L))
                .thenReturn(List.of());
        when(contributionRepository.save(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(call -> call.getArgument(0));

        EpfContribution saved = service.addContribution(
                row(LocalDate.of(2026, 5, 1), "SOMETHING", 1800, 1800, 0));

        assertEquals("CONTRIBUTION", saved.getTransactionType());
    }

    @Test
    void syncCopiesTheLastContributionOnly() {
        EpfContribution last = row(LocalDate.of(2025, 1, 1), "CONTRIBUTION", 1800, 1800, 500);
        when(contributionRepository.findByAccount_IdOrderByContributionDateDesc(2L))
                .thenReturn(List.of(
                        row(LocalDate.of(2025, 3, 1), "WITHDRAWAL", 100, 100, 0),
                        last));
        when(contributionRepository.save(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(call -> call.getArgument(0));

        EpfSyncResult result = service.syncContributions();

        assertTrue(result.getAdded() > 0);
        assertEquals(LocalDate.of(2025, 2, 1), result.getFirstDate());
        assertEquals(1800, last.getEmployeeShare(), 0.001);
        assertEquals(500, last.getVpf(), 0.001);
    }

    private EpfContribution row(LocalDate date, String type,
                                double employee, double employer, double vpf) {
        EpfContribution row = new EpfContribution();
        row.setContributionDate(date);
        row.setTransactionType(type);
        row.setEmployeeShare(employee);
        row.setEmployerShare(employer);
        row.setVpf(vpf);
        return row;
    }
}
