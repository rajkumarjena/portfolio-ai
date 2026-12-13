package com.artech.portfolio.pf.service.impl;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.pf.dto.PpfForecast;
import com.artech.portfolio.pf.dto.PpfForecastRequest;
import com.artech.portfolio.pf.dto.PpfView;
import com.artech.portfolio.pf.entity.PpfAccount;
import com.artech.portfolio.pf.entity.PpfDeposit;
import com.artech.portfolio.pf.entity.PpfInterestCredit;
import com.artech.portfolio.pf.repository.PpfAccountRepository;
import com.artech.portfolio.pf.repository.PpfDepositRepository;
import com.artech.portfolio.pf.repository.PpfInterestCreditRepository;
import com.artech.portfolio.pf.service.PpfService;
import com.artech.portfolio.pf.util.PfConstants;
import com.artech.portfolio.pf.util.PfFinancialYear;
import com.artech.portfolio.pf.util.PpfCalculator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * FIX_INCOME_V1 2b: tracks one PPF account per signed-in client, its deposits,
 * the yearly limit and the 15-year maturity with five-year extensions.
 */
@Service
public class PpfServiceImpl implements PpfService {

    private final PpfAccountRepository accountRepository;
    private final PpfDepositRepository depositRepository;
    private final PpfInterestCreditRepository interestRepository;
    private final CurrentUserService currentUserService;

    public PpfServiceImpl(PpfAccountRepository accountRepository,
                          PpfDepositRepository depositRepository,
                          PpfInterestCreditRepository interestRepository,
                          CurrentUserService currentUserService) {
        this.accountRepository = accountRepository;
        this.depositRepository = depositRepository;
        this.interestRepository = interestRepository;
        this.currentUserService = currentUserService;
    }

    @Override
    public PpfView getView() {
        PpfView view = new PpfView();
        PpfAccount account = findAccount();
        if (account == null) {
            return view;
        }
        List<PpfDeposit> deposits =
                depositRepository.findByAccount_IdOrderByDepositDateDesc(account.getId());
        List<PpfInterestCredit> credits =
                interestRepository.findByAccount_IdOrderByFinancialYearDesc(account.getId());

        double depositsTotal = deposits.stream().mapToDouble(PpfDeposit::getAmount).sum();
        double interestTotal = credits.stream().mapToDouble(PpfInterestCredit::getInterestAmount).sum();

        LocalDate today = LocalDate.now();
        double financialYearDeposits = deposits.stream()
                .filter(row -> PfFinancialYear.inSameFinancialYear(row.getDepositDate(), today))
                .mapToDouble(PpfDeposit::getAmount)
                .sum();
        LocalDate maturityDate = PpfCalculator.maturityDate(
                account.getOpeningDate(), account.getExtensionYears());

        view.setConfigured(true);
        view.setAccountNumber(account.getAccountNumber());
        view.setBankName(account.getBankName());
        view.setOpeningDate(account.getOpeningDate());
        view.setOpeningBalance(account.getOpeningBalance());
        view.setInterestRate(account.getInterestRate());
        view.setStatus(account.getStatus());
        view.setExtensionYears(account.getExtensionYears());
        view.setNotes(account.getNotes());
        view.setMaturityDate(maturityDate);
        view.setMatured(PpfCalculator.isMatured(maturityDate, today));
        view.setLockInYears(PfConstants.PPF_LOCK_IN_YEARS
                + account.getExtensionYears() * PfConstants.PPF_EXTENSION_YEARS);
        view.setDepositsTotal(depositsTotal);
        view.setInterestTotal(interestTotal);
        view.setCurrentBalance(currentBalance(account));
        view.setFinancialYear(PfFinancialYear.label(today));
        view.setFinancialYearDeposits(financialYearDeposits);
        view.setFinancialYearLimit(PfConstants.PPF_YEARLY_LIMIT);
        view.setFinancialYearRemaining(
                Math.max(0, PfConstants.PPF_YEARLY_LIMIT - financialYearDeposits));
        view.setDeposits(deposits);
        view.setInterestCredits(credits);
        return view;
    }

    @Override
    public PpfForecast forecast(PpfForecastRequest request) {
        PpfAccount account = requireAccount();
        double rate = account.getInterestRate() > 0
                ? account.getInterestRate() : PfConstants.PPF_DEFAULT_INTEREST_RATE;
        return PpfCalculator.forecast(request, currentBalance(account), rate, LocalDate.now());
    }

    @Override
    @Transactional
    public PpfAccount saveAccount(PpfAccount details) {
        if (details.getAccountNumber() == null || details.getAccountNumber().isBlank()) {
            throw new RuntimeException("PPF account number is required");
        }
        if (details.getBankName() == null || details.getBankName().isBlank()) {
            throw new RuntimeException("Bank name is required");
        }
        if (details.getOpeningDate() == null) {
            throw new RuntimeException("Opening date is required");
        }
        if (details.getOpeningBalance() < 0) {
            throw new RuntimeException("Opening balance cannot be negative");
        }
        if (details.getExtensionYears() < 0) {
            throw new RuntimeException("Extension years cannot be negative");
        }
        Client me = currentUserService.requireClient();
        PpfAccount account = findAccount();
        if (account == null) {
            account = new PpfAccount();
            account.setClient(me);
        }
        account.setAccountNumber(details.getAccountNumber().trim());
        account.setBankName(details.getBankName().trim());
        account.setOpeningDate(details.getOpeningDate());
        account.setOpeningBalance(details.getOpeningBalance());
        account.setInterestRate(details.getInterestRate() > 0
                ? details.getInterestRate() : PfConstants.PPF_DEFAULT_INTEREST_RATE);
        account.setExtensionYears(details.getExtensionYears());
        account.setStatus(details.getExtensionYears() > 0
                ? PfConstants.STATUS_EXTENDED
                : (details.getStatus() == null || details.getStatus().isBlank()
                        ? PfConstants.STATUS_ACTIVE : details.getStatus()));
        account.setNotes(details.getNotes());
        return accountRepository.save(account);
    }

    @Override
    @Transactional
    public PpfDeposit addDeposit(PpfDeposit details) {
        PpfAccount account = requireAccount();
        if (details.getDepositDate() == null) {
            throw new RuntimeException("Deposit date is required");
        }
        if (details.getAmount() <= 0) {
            throw new RuntimeException("Deposit amount must be more than zero");
        }
        double alreadyDeposited = depositRepository
                .findByAccount_IdOrderByDepositDateDesc(account.getId()).stream()
                .filter(row -> PfFinancialYear.inSameFinancialYear(
                        row.getDepositDate(), details.getDepositDate()))
                .mapToDouble(PpfDeposit::getAmount)
                .sum();
        if (alreadyDeposited + details.getAmount() > PfConstants.PPF_YEARLY_LIMIT) {
            throw new RuntimeException("This deposit crosses the PPF yearly limit of "
                    + Math.round(PfConstants.PPF_YEARLY_LIMIT)
                    + " for FY " + PfFinancialYear.label(details.getDepositDate())
                    + " (already deposited " + Math.round(alreadyDeposited) + ")");
        }
        PpfDeposit row = new PpfDeposit();
        row.setAccount(account);
        row.setDepositDate(details.getDepositDate());
        row.setAmount(details.getAmount());
        row.setDepositType(PfConstants.DEPOSIT_MONTHLY.equals(details.getDepositType())
                ? PfConstants.DEPOSIT_MONTHLY : PfConstants.DEPOSIT_LUMP_SUM);
        row.setNotes(details.getNotes());
        return depositRepository.save(row);
    }

    @Override
    @Transactional
    public void deleteDeposit(Long id) {
        PpfDeposit row = depositRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("PPF deposit not found with id " + id));
        requireOwner(row.getAccount());
        depositRepository.delete(row);
    }

    @Override
    @Transactional
    public PpfInterestCredit addInterestCredit(PpfInterestCredit details) {
        PpfAccount account = requireAccount();
        if (details.getFinancialYear() == null || details.getFinancialYear().isBlank()) {
            details.setFinancialYear(PfFinancialYear.label(LocalDate.now()));
        }
        if (details.getInterestAmount() <= 0) {
            throw new RuntimeException("Interest amount must be more than zero");
        }
        PpfInterestCredit row = new PpfInterestCredit();
        row.setAccount(account);
        row.setFinancialYear(details.getFinancialYear().trim());
        row.setInterestAmount(details.getInterestAmount());
        row.setCreditedDate(details.getCreditedDate());
        row.setNotes(details.getNotes());
        return interestRepository.save(row);
    }

    @Override
    @Transactional
    public void deleteInterestCredit(Long id) {
        PpfInterestCredit row = interestRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("PPF interest credit not found with id " + id));
        requireOwner(row.getAccount());
        interestRepository.delete(row);
    }

    /** Opening balance plus every deposit and every interest credit. */
    private double currentBalance(PpfAccount account) {
        double depositsTotal = depositRepository
                .findByAccount_IdOrderByDepositDateDesc(account.getId()).stream()
                .mapToDouble(PpfDeposit::getAmount).sum();
        double interestTotal = interestRepository
                .findByAccount_IdOrderByFinancialYearDesc(account.getId()).stream()
                .mapToDouble(PpfInterestCredit::getInterestAmount).sum();
        return account.getOpeningBalance() + depositsTotal + interestTotal;
    }

    private PpfAccount findAccount() {
        Client me = currentUserService.requireClient();
        List<PpfAccount> accounts =
                accountRepository.findByClientIdOrderByIdAsc(me.getId());
        return accounts.isEmpty() ? null : accounts.get(0);
    }

    private PpfAccount requireAccount() {
        PpfAccount account = findAccount();
        if (account == null) {
            throw new RuntimeException("Set up the PPF account first");
        }
        return account;
    }

    private void requireOwner(PpfAccount account) {
        Client me = currentUserService.requireClient();
        if (account == null || account.getClient() == null
                || !me.getId().equals(account.getClient().getId())) {
            throw new RuntimeException("PPF record not found");
        }
    }
}
