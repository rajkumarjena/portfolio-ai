package com.artech.portfolio.apy.service.impl;

import com.artech.portfolio.apy.dto.ApyReport;
import com.artech.portfolio.apy.dto.ApyView;
import com.artech.portfolio.apy.entity.ApyAccount;
import com.artech.portfolio.apy.repository.ApyAccountRepository;
import com.artech.portfolio.apy.service.ApyService;
import com.artech.portfolio.apy.util.ApyCalculator;
import com.artech.portfolio.apy.util.ApyConstants;
import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.client.entity.ClientBankAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * APY-NPS.md 1, 2, 3: one Atal Pension Yojana account per signed-in client,
 * the same way the PPF account is kept. Every write binds the owner from the
 * session and the bank name is copied from the client's own bank accounts when
 * one is picked.
 */
@Service
public class ApyServiceImpl implements ApyService {

    private final ApyAccountRepository accountRepository;
    private final CurrentUserService currentUserService;

    public ApyServiceImpl(ApyAccountRepository accountRepository,
                          CurrentUserService currentUserService) {
        this.accountRepository = accountRepository;
        this.currentUserService = currentUserService;
    }

    @Override
    public ApyView getView() {
        ApyView view = new ApyView();
        Client me = currentUserService.requireClient();
        view.setBankAccounts(bankOptions(me));
        ApyAccount account = findAccount();
        if (account == null) {
            return view;
        }
        view.setConfigured(true);
        view.setPran(account.getPran());
        view.setRegistrationDate(account.getRegistrationDate());
        view.setDateOfBirth(account.getDateOfBirth());
        view.setMemberName(account.getMemberName());
        view.setIraStatus(account.getIraStatus());
        view.setNomineeName(account.getNomineeName());
        view.setNomineePercentage(account.getNomineePercentage());
        view.setMobile(account.getMobile());
        view.setEmail(account.getEmail());
        view.setBankAccountId(account.getBankAccountId());
        view.setBankName(account.getBankName());
        view.setSavingBankAccountNumber(account.getSavingBankAccountNumber());
        view.setApyBankName(account.getApyBankName());
        view.setApyBankAccountNumber(account.getApyBankAccountNumber());
        view.setApyBankBranch(account.getApyBankBranch());
        view.setApyBankBranchAddress(account.getApyBankBranchAddress());
        view.setApySpRegNo(account.getApySpRegNo());
        view.setPensionAmount(account.getPensionAmount());
        view.setContributionAmount(account.getContributionAmount());
        view.setPeriodicity(ApyConstants.normalizePeriodicity(account.getPeriodicity()));
        view.setInterestRate(account.getInterestRate());
        view.setContributionStartDate(account.getContributionStartDate());
        view.setNotes(account.getNotes());

        LocalDate today = LocalDate.now();
        ApyReport report = ApyCalculator.report(account, null, null, null, today);
        view.setAsOn(today);
        view.setTotalContributions(report.getTotalContributions());
        view.setTotalContribution(report.getTotalContribution());
        view.setCurrentValue(report.getCurrentValue());
        view.setGain(report.getGain());
        return view;
    }

    @Override
    public ApyReport report(String financialYear, LocalDate from, LocalDate to) {
        ApyAccount account = findAccount();
        if (account == null) {
            return new ApyReport();
        }
        return ApyCalculator.report(account, financialYear, from, to, LocalDate.now());
    }

    @Override
    @Transactional
    public ApyAccount saveAccount(ApyAccount details) {
        if (details.getPran() == null || details.getPran().isBlank()) {
            throw new RuntimeException("PRAN is required");
        }
        if (details.getContributionAmount() <= 0) {
            throw new RuntimeException("Contribution amount must be more than zero");
        }
        if (details.getContributionStartDate() == null) {
            throw new RuntimeException("Contribution start date is required");
        }
        if (details.getInterestRate() < 0 || details.getInterestRate() > 100) {
            throw new RuntimeException("Interest rate must be between 0 and 100");
        }
        if (details.getPensionAmount() < 0) {
            throw new RuntimeException("Pension amount cannot be negative");
        }
        Client me = currentUserService.requireClient();
        ClientBankAccount bank = bankAccount(me, details.getBankAccountId());
        if (details.getBankAccountId() != null && bank == null) {
            throw new RuntimeException("Pick a bank account from the client profile");
        }

        ApyAccount account = findAccount();
        if (account == null) {
            account = new ApyAccount();
            account.setClient(me);
        }
        account.setPran(details.getPran().trim());
        account.setRegistrationDate(details.getRegistrationDate());
        account.setDateOfBirth(details.getDateOfBirth());
        account.setIraStatus(details.getIraStatus());
        account.setNomineeName(details.getNomineeName());
        account.setNomineePercentage(details.getNomineePercentage());
        account.setMobile(details.getMobile());
        account.setEmail(details.getEmail());
        account.setBankAccountId(bank == null ? null : bank.getId());
        account.setBankName(bank != null ? bank.getBankName() : details.getBankName());
        account.setSavingBankAccountNumber(bank != null
                && (details.getSavingBankAccountNumber() == null
                || details.getSavingBankAccountNumber().isBlank())
                ? bank.getAccountNumber() : details.getSavingBankAccountNumber());
        account.setApyBankName(details.getApyBankName());
        account.setApyBankAccountNumber(details.getApyBankAccountNumber());
        account.setApyBankBranch(details.getApyBankBranch());
        account.setApyBankBranchAddress(details.getApyBankBranchAddress());
        account.setApySpRegNo(details.getApySpRegNo());
        account.setPensionAmount(details.getPensionAmount());
        account.setContributionAmount(details.getContributionAmount());
        account.setPeriodicity(ApyConstants.normalizePeriodicity(details.getPeriodicity()));
        account.setInterestRate(details.getInterestRate());
        account.setContributionStartDate(details.getContributionStartDate());
        account.setNotes(details.getNotes());
        return accountRepository.save(account);
    }

    private List<ApyView.BankOption> bankOptions(Client client) {
        List<ApyView.BankOption> options = new ArrayList<>();
        if (client == null || client.getBankAccounts() == null) {
            return options;
        }
        for (ClientBankAccount bank : client.getBankAccounts()) {
            ApyView.BankOption option = new ApyView.BankOption();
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

    private ApyAccount findAccount() {
        Client me = currentUserService.requireClient();
        List<ApyAccount> accounts = accountRepository.findByClientIdOrderByIdAsc(me.getId());
        return accounts.isEmpty() ? null : accounts.get(0);
    }
}
