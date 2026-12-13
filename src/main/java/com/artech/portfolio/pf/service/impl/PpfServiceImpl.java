package com.artech.portfolio.pf.service.impl;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.client.entity.ClientBankAccount;
import com.artech.portfolio.pf.dto.PfForecast;
import com.artech.portfolio.pf.dto.PfForecastRequest;
import com.artech.portfolio.pf.dto.PpfReport;
import com.artech.portfolio.pf.dto.PpfView;
import com.artech.portfolio.pf.entity.PpfAccount;
import com.artech.portfolio.pf.entity.PpfDeposit;
import com.artech.portfolio.pf.entity.PpfRate;
import com.artech.portfolio.pf.repository.PpfAccountRepository;
import com.artech.portfolio.pf.repository.PpfDepositRepository;
import com.artech.portfolio.pf.repository.PpfRateRepository;
import com.artech.portfolio.pf.service.PpfService;
import com.artech.portfolio.pf.util.PfConstants;
import com.artech.portfolio.pf.util.PfFinancialYear;
import com.artech.portfolio.pf.util.PfForecastCalculator;
import com.artech.portfolio.pf.util.PpfCalculator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * FIX_INCOME_V3: tracks one PPF account per signed-in client. The account
 * header comes from the bank statement, the bank name is picked from the
 * client's own bank accounts, and every write binds the account from the
 * session so a request never supplies an owner.
 */
@Service
public class PpfServiceImpl implements PpfService {

    private final PpfAccountRepository accountRepository;
    private final PpfDepositRepository depositRepository;
    private final PpfRateRepository rateRepository;
    private final CurrentUserService currentUserService;

    public PpfServiceImpl(PpfAccountRepository accountRepository,
                          PpfDepositRepository depositRepository,
                          PpfRateRepository rateRepository,
                          CurrentUserService currentUserService) {
        this.accountRepository = accountRepository;
        this.depositRepository = depositRepository;
        this.rateRepository = rateRepository;
        this.currentUserService = currentUserService;
    }

    @Override
    public PpfView getView() {
        PpfView view = new PpfView();
        Client me = currentUserService.requireClient();
        view.setBankAccounts(bankOptions(me));
        PpfAccount account = findAccount();
        if (account == null) {
            return view;
        }
        List<PpfDeposit> deposits = deposits(account.getId());
        List<PpfRate> rates = rates(account.getId());
        PpfReport report = PpfCalculator.report(account, deposits, rates,
                PfFinancialYear.longLabel(LocalDate.now()), LocalDate.now());

        view.setConfigured(true);
        view.setAccountNumber(account.getAccountNumber());
        view.setBankAccountId(account.getBankAccountId());
        view.setBankName(account.getBankName());
        view.setMemberName(account.getMemberName());
        view.setNominee(account.getNominee());
        view.setStatus(account.getStatus());
        view.setAccountOpenDate(account.getAccountOpenDate());
        view.setMaturityDate(report.getMaturityDate());
        view.setMatured(PpfCalculator.isMatured(report.getMaturityDate(), LocalDate.now()));
        view.setOpeningDate(account.getOpeningDate());
        view.setOpeningBalance(PpfCalculator.round2(account.getOpeningBalance()));
        view.setDepositsTotal(PpfCalculator.round2(
                deposits.stream().mapToDouble(PpfDeposit::getAmount).sum()));
        view.setInterestTotal(report.getTotalInterest());
        view.setCurrentBalance(report.getClosingBalance());

        LocalDate today = LocalDate.now();
        double financialYearDeposits = deposits.stream()
                .filter(row -> PfFinancialYear.inSameFinancialYear(row.getDepositDate(), today))
                .mapToDouble(PpfDeposit::getAmount)
                .sum();
        view.setFinancialYear(PfFinancialYear.label(today));
        view.setFinancialYearDeposits(PpfCalculator.round2(financialYearDeposits));
        view.setFinancialYearLimit(PfConstants.PPF_YEARLY_LIMIT);
        view.setFinancialYearRemaining(PpfCalculator.round2(
                Math.max(0, PfConstants.PPF_YEARLY_LIMIT - financialYearDeposits)));

        view.setDeposits(deposits);
        view.setRates(rates);
        return view;
    }

    @Override
    public PpfReport report(String financialYear) {
        PpfAccount account = findAccount();
        if (account == null) {
            return new PpfReport();
        }
        PpfReport report = PpfCalculator.report(account, deposits(account.getId()),
                rates(account.getId()), financialYear, LocalDate.now());
        report.setBankName(account.getBankName());
        return report;
    }

    @Override
    public PfForecast forecast(PfForecastRequest request) {
        PpfAccount account = requireAccount();
        double balance = PpfCalculator.report(account, deposits(account.getId()),
                rates(account.getId()), PfFinancialYear.longLabel(LocalDate.now()),
                LocalDate.now()).getClosingBalance();
        double rate = request.getInterestRate() > 0
                ? request.getInterestRate() : PfConstants.PPF_DEFAULT_INTEREST_RATE;
        request.setInterestRate(rate);
        return PfForecastCalculator.forecast(balance, request, LocalDate.now());
    }

    @Override
    @Transactional
    public PpfAccount saveAccount(PpfAccount details) {
        if (details.getAccountNumber() == null || details.getAccountNumber().isBlank()) {
            throw new RuntimeException("PPF account number is required");
        }
        if (details.getAccountOpenDate() == null) {
            throw new RuntimeException("Account open date is required");
        }
        if (details.getOpeningDate() == null) {
            throw new RuntimeException("Carried-forward balance date is required");
        }
        if (details.getOpeningBalance() < 0) {
            throw new RuntimeException("Carried-forward balance cannot be negative");
        }
        Client me = currentUserService.requireClient();
        ClientBankAccount bank = bankAccount(me, details.getBankAccountId());
        if (bank == null) {
            throw new RuntimeException("Pick the bank account that holds the PPF account");
        }

        PpfAccount account = findAccount();
        if (account == null) {
            account = new PpfAccount();
            account.setClient(me);
        }
        account.setAccountNumber(details.getAccountNumber().trim());
        account.setBankAccountId(bank.getId());
        account.setBankName(bank.getBankName());
        account.setNominee(details.getNominee());
        account.setStatus(PfConstants.PPF_STATUS_CLOSED.equals(details.getStatus())
                ? PfConstants.PPF_STATUS_CLOSED : PfConstants.PPF_STATUS_OPEN);
        account.setAccountOpenDate(details.getAccountOpenDate());
        account.setMaturityDate(details.getMaturityDate());
        account.setOpeningDate(details.getOpeningDate());
        account.setOpeningBalance(details.getOpeningBalance());
        account.setNotes(details.getNotes());
        return accountRepository.save(account);
    }

    @Override
    @Transactional
    public PpfRate saveRate(PpfRate details) {
        PpfAccount account = requireAccount();
        if (details.getEffectiveDate() == null) {
            throw new RuntimeException("Effective date is required");
        }
        if (details.getInterestRate() <= 0 || details.getInterestRate() > 100) {
            throw new RuntimeException("Interest rate must be between 0 and 100");
        }
        PpfRate row = rateRepository
                .findByAccount_IdAndEffectiveDate(account.getId(), details.getEffectiveDate())
                .orElseGet(PpfRate::new);
        row.setAccount(account);
        row.setEffectiveDate(details.getEffectiveDate());
        row.setInterestRate(details.getInterestRate());
        row.setNotes(details.getNotes());
        return rateRepository.save(row);
    }

    @Override
    @Transactional
    public void deleteRate(Long id) {
        PpfRate row = rateRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("PPF interest rate not found with id " + id));
        requireOwner(row.getAccount());
        rateRepository.delete(row);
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
        double alreadyDeposited = deposits(account.getId()).stream()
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

    private List<PpfView.BankOption> bankOptions(Client client) {
        List<PpfView.BankOption> options = new ArrayList<>();
        if (client == null || client.getBankAccounts() == null) {
            return options;
        }
        for (ClientBankAccount bank : client.getBankAccounts()) {
            PpfView.BankOption option = new PpfView.BankOption();
            option.setId(bank.getId());
            option.setBankName(bank.getBankName());
            option.setAccountNumber(bank.getAccountNumber());
            option.setIfsc(bank.getIfsc());
            options.add(option);
        }
        return options;
    }

    private ClientBankAccount bankAccount(Client client, Long id) {
        if (id == null || client == null || client.getBankAccounts() == null) {
            return null;
        }
        for (ClientBankAccount bank : client.getBankAccounts()) {
            if (id.equals(bank.getId())) {
                return bank;
            }
        }
        return null;
    }

    private List<PpfDeposit> deposits(Long accountId) {
        return depositRepository.findByAccount_IdOrderByDepositDateDesc(accountId);
    }

    private List<PpfRate> rates(Long accountId) {
        return rateRepository.findByAccount_IdOrderByEffectiveDateDesc(accountId);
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
