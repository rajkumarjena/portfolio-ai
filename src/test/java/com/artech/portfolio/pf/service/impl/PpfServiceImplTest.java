package com.artech.portfolio.pf.service.impl;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.client.entity.ClientBankAccount;
import com.artech.portfolio.pf.dto.PpfReport;
import com.artech.portfolio.pf.dto.PpfView;
import com.artech.portfolio.pf.entity.PpfAccount;
import com.artech.portfolio.pf.entity.PpfDeposit;
import com.artech.portfolio.pf.entity.PpfRate;
import com.artech.portfolio.pf.repository.PpfAccountRepository;
import com.artech.portfolio.pf.repository.PpfDepositRepository;
import com.artech.portfolio.pf.repository.PpfRateRepository;
import com.artech.portfolio.pf.util.PfFinancialYear;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * FIX_INCOME_V3: the PPF view carries the account header, the bank accounts the
 * client can pick from, the declared rates and the computed yearly interest.
 */
class PpfServiceImplTest {

    private PpfAccountRepository accountRepository;
    private PpfDepositRepository depositRepository;
    private PpfRateRepository rateRepository;
    private PpfServiceImpl service;
    private PpfAccount account;
    private ClientBankAccount bank;

    @BeforeEach
    void setUp() {
        accountRepository = mock(PpfAccountRepository.class);
        depositRepository = mock(PpfDepositRepository.class);
        rateRepository = mock(PpfRateRepository.class);
        CurrentUserService currentUserService = mock(CurrentUserService.class);
        service = new PpfServiceImpl(accountRepository, depositRepository,
                rateRepository, currentUserService);

        Client me = new Client();
        me.setId(4L);
        me.setName("RAJ KUMAR JENA");
        bank = new ClientBankAccount();
        bank.setId(7L);
        bank.setBankName("State Bank of India");
        bank.setAccountNumber("31607816351");
        bank.setIfsc("SBIN0009044");
        me.addBankAccount(bank);
        when(currentUserService.requireClient()).thenReturn(me);

        account = new PpfAccount();
        account.setId(1L);
        account.setClient(me);
        account.setAccountNumber("31607816351");
        account.setBankAccountId(7L);
        account.setBankName("State Bank of India");
        account.setNominee("Y");
        account.setStatus("OPEN");
        account.setAccountOpenDate(LocalDate.of(2011, 1, 31));
        account.setOpeningDate(PfFinancialYear.start(LocalDate.now()).minusDays(1));
        account.setOpeningBalance(100000);
        when(accountRepository.findByClientIdOrderByIdAsc(4L))
                .thenReturn(List.of(account));

        PpfRate rate = new PpfRate();
        rate.setId(3L);
        rate.setAccount(account);
        rate.setEffectiveDate(PfFinancialYear.start(LocalDate.now()));
        rate.setInterestRate(7.1);
        when(rateRepository.findByAccount_IdOrderByEffectiveDateDesc(1L))
                .thenReturn(List.of(rate));
        when(depositRepository.findByAccount_IdOrderByDepositDateDesc(1L))
                .thenReturn(List.of());
    }

    @Test
    void viewCarriesTheHeaderAndComputesTheInterestAtTheDeclaredRate() {
        PpfView view = service.getView();

        assertTrue(view.isConfigured());
        assertEquals("RAJ KUMAR JENA", view.getMemberName());
        assertEquals("State Bank of India", view.getBankName());
        assertEquals("Y", view.getNominee());
        assertEquals(LocalDate.of(2011, 1, 31), view.getAccountOpenDate());
        assertEquals(LocalDate.of(2026, 1, 31), view.getMaturityDate());
        assertTrue(view.isMatured());

        assertEquals(1, view.getBankAccounts().size());
        assertEquals(7L, view.getBankAccounts().get(0).getId());

        // 1,00,000 at 7.1% for the running year.
        assertEquals(7100, view.getInterestTotal(), 0.01);
        assertEquals(107100, view.getCurrentBalance(), 0.01);
        assertEquals(150000, view.getFinancialYearLimit(), 0.001);
    }

    @Test
    void reportUsesTheSelectedFinancialYear() {
        PpfReport report = service.report(PfFinancialYear.longLabel(LocalDate.now()));

        assertTrue(report.isConfigured());
        assertEquals("State Bank of India", report.getBankName());
        assertEquals(1, report.getYears().size());
        assertEquals(7100, report.getTotalInterest(), 0.01);
        assertEquals(107100, report.getClosingBalance(), 0.01);
    }

    @Test
    void theAccountSavesTheBankNameFromThePickedBankAccount() {
        when(accountRepository.save(any(PpfAccount.class)))
                .thenAnswer(call -> call.getArgument(0));

        PpfAccount details = new PpfAccount();
        details.setAccountNumber("31607816351");
        details.setBankAccountId(7L);
        details.setAccountOpenDate(LocalDate.of(2011, 1, 31));
        details.setOpeningDate(LocalDate.of(2025, 3, 31));
        details.setOpeningBalance(2778268);
        details.setNominee("Y");

        PpfAccount saved = service.saveAccount(details);

        assertEquals("State Bank of India", saved.getBankName());
        assertEquals("OPEN", saved.getStatus());
        assertEquals(2778268, saved.getOpeningBalance(), 0.01);
    }

    @Test
    void aBankAccountOutsideTheClientProfileIsRejected() {
        PpfAccount details = new PpfAccount();
        details.setAccountNumber("31607816351");
        details.setBankAccountId(99L);
        details.setAccountOpenDate(LocalDate.of(2011, 1, 31));
        details.setOpeningDate(LocalDate.of(2025, 3, 31));

        RuntimeException error = assertThrows(RuntimeException.class,
                () -> service.saveAccount(details));
        assertTrue(error.getMessage().contains("Pick the bank account"));
    }

    @Test
    void depositAboveTheYearlyLimitIsRejected() {
        LocalDate thisYear = PfFinancialYear.start(LocalDate.now()).plusDays(10);
        PpfDeposit existing = new PpfDeposit();
        existing.setId(1L);
        existing.setAccount(account);
        existing.setDepositDate(thisYear);
        existing.setAmount(140000);
        when(depositRepository.findByAccount_IdOrderByDepositDateDesc(1L))
                .thenReturn(List.of(existing));

        PpfDeposit extra = new PpfDeposit();
        extra.setDepositDate(thisYear.plusDays(30));
        extra.setAmount(20000);

        RuntimeException error = assertThrows(RuntimeException.class,
                () -> service.addDeposit(extra));
        assertTrue(error.getMessage().contains("yearly limit"));
    }
}
