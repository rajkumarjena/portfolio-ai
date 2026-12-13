package com.artech.portfolio.pf.service.impl;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.pf.dto.PpfView;
import com.artech.portfolio.pf.entity.PpfAccount;
import com.artech.portfolio.pf.entity.PpfDeposit;
import com.artech.portfolio.pf.entity.PpfInterestCredit;
import com.artech.portfolio.pf.repository.PpfAccountRepository;
import com.artech.portfolio.pf.repository.PpfDepositRepository;
import com.artech.portfolio.pf.repository.PpfInterestCreditRepository;
import com.artech.portfolio.pf.util.PfFinancialYear;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * FIX_INCOME_V1 2b: the PPF view adds opening balance, deposits and interest,
 * and the yearly deposit limit is enforced.
 */
class PpfServiceImplTest {

    private PpfAccountRepository accountRepository;
    private PpfDepositRepository depositRepository;
    private PpfInterestCreditRepository interestRepository;
    private PpfServiceImpl service;
    private PpfAccount account;

    @BeforeEach
    void setUp() {
        accountRepository = mock(PpfAccountRepository.class);
        depositRepository = mock(PpfDepositRepository.class);
        interestRepository = mock(PpfInterestCreditRepository.class);
        CurrentUserService currentUserService = mock(CurrentUserService.class);
        service = new PpfServiceImpl(accountRepository, depositRepository,
                interestRepository, currentUserService);

        Client me = new Client();
        me.setId(4L);
        when(currentUserService.requireClient()).thenReturn(me);

        account = new PpfAccount();
        account.setId(1L);
        account.setClient(me);
        account.setAccountNumber("12345678901");
        account.setBankName("State Bank of India");
        account.setOpeningDate(LocalDate.of(2020, 4, 1));
        account.setOpeningBalance(100000);
        account.setInterestRate(7.1);
        when(accountRepository.findByClientIdOrderByIdAsc(4L))
                .thenReturn(List.of(account));
    }

    @Test
    void viewAddsOpeningBalanceDepositsInterestAndTracksTheYearlyLimit() {
        LocalDate thisYear = PfFinancialYear.start(LocalDate.now()).plusDays(10);
        LocalDate lastYear = thisYear.minusYears(1);

        PpfDeposit current = deposit(thisYear, 50000);
        PpfDeposit previous = deposit(lastYear, 100000);
        when(depositRepository.findByAccount_IdOrderByDepositDateDesc(1L))
                .thenReturn(List.of(current, previous));

        PpfInterestCredit credit = new PpfInterestCredit();
        credit.setId(9L);
        credit.setAccount(account);
        credit.setFinancialYear(PfFinancialYear.label(thisYear));
        credit.setInterestAmount(7100);
        when(interestRepository.findByAccount_IdOrderByFinancialYearDesc(1L))
                .thenReturn(List.of(credit));

        PpfView view = service.getView();

        assertEquals(150000, view.getDepositsTotal(), 0.001);
        assertEquals(7100, view.getInterestTotal(), 0.001);
        assertEquals(257100, view.getCurrentBalance(), 0.001);
        assertEquals(50000, view.getFinancialYearDeposits(), 0.001);
        assertEquals(150000, view.getFinancialYearLimit(), 0.001);
        assertEquals(100000, view.getFinancialYearRemaining(), 0.001);
        assertEquals(LocalDate.of(2035, 4, 1), view.getMaturityDate());
    }

    @Test
    void depositAboveTheYearlyLimitIsRejected() {
        LocalDate thisYear = PfFinancialYear.start(LocalDate.now()).plusDays(10);
        when(depositRepository.findByAccount_IdOrderByDepositDateDesc(1L))
                .thenReturn(List.of(deposit(thisYear, 140000)));

        PpfDeposit extra = new PpfDeposit();
        extra.setDepositDate(thisYear.plusDays(30));
        extra.setAmount(20000);

        RuntimeException error = assertThrows(RuntimeException.class,
                () -> service.addDeposit(extra));
        assertEquals(true, error.getMessage().contains("yearly limit"));
    }

    private PpfDeposit deposit(LocalDate date, double amount) {
        PpfDeposit row = new PpfDeposit();
        row.setId(1L);
        row.setAccount(account);
        row.setDepositDate(date);
        row.setAmount(amount);
        row.setDepositType("LUMP_SUM");
        return row;
    }
}
