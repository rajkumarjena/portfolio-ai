package com.artech.portfolio.pf.service.impl;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.pf.dto.EpfReport;
import com.artech.portfolio.pf.dto.EpfSyncResult;
import com.artech.portfolio.pf.dto.EpfView;
import com.artech.portfolio.pf.dto.PfForecast;
import com.artech.portfolio.pf.dto.PfForecastRequest;
import com.artech.portfolio.pf.entity.EpfAccount;
import com.artech.portfolio.pf.entity.EpfContribution;
import com.artech.portfolio.pf.entity.EpfRate;
import com.artech.portfolio.pf.repository.EpfAccountRepository;
import com.artech.portfolio.pf.repository.EpfContributionRepository;
import com.artech.portfolio.pf.repository.EpfRateRepository;
import com.artech.portfolio.pf.service.EpfService;
import com.artech.portfolio.pf.util.EpfCalculator;
import com.artech.portfolio.pf.util.PfFinancialYear;
import com.artech.portfolio.pf.util.PfForecastCalculator;
import com.artech.portfolio.pf.util.PfConstants;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * FIX_INCOME_V2: tracks one EPF account per signed-in client.
 *
 * <p>Every write binds the account from the session - a request never supplies
 * an owner or an account id, so one client can never touch another's passbook
 * (the same rule the FD module follows).</p>
 */
@Service
public class EpfServiceImpl implements EpfService {

    private final EpfAccountRepository accountRepository;
    private final EpfContributionRepository contributionRepository;
    private final EpfRateRepository rateRepository;
    private final CurrentUserService currentUserService;

    public EpfServiceImpl(EpfAccountRepository accountRepository,
                          EpfContributionRepository contributionRepository,
                          EpfRateRepository rateRepository,
                          CurrentUserService currentUserService) {
        this.accountRepository = accountRepository;
        this.contributionRepository = contributionRepository;
        this.rateRepository = rateRepository;
        this.currentUserService = currentUserService;
    }

    @Override
    public EpfView getView() {
        EpfView view = new EpfView();
        EpfAccount account = findAccount();
        if (account == null) {
            return view;
        }
        List<EpfContribution> rows = contributions(account.getId());

        double employee = 0;
        double employer = 0;
        double vpf = 0;
        double transfer = 0;
        double withdrawal = 0;
        for (EpfContribution row : rows) {
            if (PfConstants.EPF_WITHDRAWAL.equals(EpfCalculator.transactionType(row))) {
                withdrawal += row.getTotal();
            } else if (PfConstants.EPF_TRANSFER_IN.equals(EpfCalculator.transactionType(row))) {
                transfer += row.getTotal();
            } else {
                employee += row.getEmployeeShare();
                employer += row.getEmployerShare();
                vpf += row.getVpf();
            }
        }

        view.setConfigured(true);
        view.setUan(account.getUan());
        view.setEmployerName(account.getEmployerName());
        view.setMemberName(account.getMemberName());
        view.setOpeningDate(account.getOpeningDate());
        view.setOpeningEmployeeBalance(account.getOpeningEmployeeBalance());
        view.setOpeningEmployerBalance(account.getOpeningEmployerBalance());
        view.setOpeningBalance(account.getOpeningBalance());
        view.setNotes(account.getNotes());
        view.setEmployeeShareTotal(EpfCalculator.round2(employee));
        view.setEmployerShareTotal(EpfCalculator.round2(employer));
        view.setVpfTotal(EpfCalculator.round2(vpf));
        view.setTransferInTotal(EpfCalculator.round2(transfer));
        view.setWithdrawalTotal(EpfCalculator.round2(withdrawal));
        view.setContributionTotal(EpfCalculator.round2(employee + employer + vpf));
        view.setContributions(rows);
        view.setRates(rateRepository.findByAccount_IdOrderByEffectiveDateDesc(account.getId()));
        return view;
    }

    @Override
    public EpfReport report(String financialYear) {
        EpfAccount account = findAccount();
        if (account == null) {
            return new EpfReport();
        }
        return EpfCalculator.report(account, contributions(account.getId()),
                rateRepository.findByAccount_IdOrderByEffectiveDateDesc(account.getId()),
                financialYear, LocalDate.now());
    }

    @Override
    public PfForecast forecast(PfForecastRequest request) {
        EpfAccount account = requireAccount();
        EpfReport current = EpfCalculator.report(account, contributions(account.getId()),
                rateRepository.findByAccount_IdOrderByEffectiveDateDesc(account.getId()),
                PfFinancialYear.longLabel(LocalDate.now()), LocalDate.now());
        return PfForecastCalculator.forecast(current.getTotalClosing(), request, LocalDate.now());
    }

    @Override
    @Transactional
    public EpfAccount saveAccount(EpfAccount details) {
        if (details.getUan() == null || details.getUan().isBlank()) {
            throw new RuntimeException("UAN is required");
        }
        if (details.getOpeningDate() == null) {
            throw new RuntimeException("Opening date is required");
        }
        if (details.getOpeningEmployeeBalance() < 0 || details.getOpeningEmployerBalance() < 0) {
            throw new RuntimeException("Opening balances cannot be negative");
        }
        Client me = currentUserService.requireClient();
        EpfAccount account = findAccount();
        if (account == null) {
            account = new EpfAccount();
            account.setClient(me);
        }
        account.setUan(details.getUan().trim());
        account.setEmployerName(details.getEmployerName());
        account.setOpeningDate(details.getOpeningDate());
        account.setOpeningEmployeeBalance(details.getOpeningEmployeeBalance());
        account.setOpeningEmployerBalance(details.getOpeningEmployerBalance());
        account.setNotes(details.getNotes());
        return accountRepository.save(account);
    }

    @Override
    @Transactional
    public EpfRate saveRate(EpfRate details) {
        EpfAccount account = requireAccount();
        if (details.getEffectiveDate() == null) {
            throw new RuntimeException("Effective date is required");
        }
        if (details.getInterestRate() <= 0 || details.getInterestRate() > 100) {
            throw new RuntimeException("Interest rate must be between 0 and 100");
        }
        EpfRate row = rateRepository
                .findByAccount_IdAndEffectiveDate(account.getId(), details.getEffectiveDate())
                .orElseGet(EpfRate::new);
        row.setAccount(account);
        row.setEffectiveDate(details.getEffectiveDate());
        row.setInterestRate(details.getInterestRate());
        row.setNotes(details.getNotes());
        return rateRepository.save(row);
    }

    @Override
    @Transactional
    public void deleteRate(Long id) {
        EpfRate row = rateRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("EPF interest rate not found with id " + id));
        requireOwner(row.getAccount());
        rateRepository.delete(row);
    }

    @Override
    @Transactional
    public EpfContribution addContribution(EpfContribution details) {
        EpfAccount account = requireAccount();
        if (details.getContributionDate() == null) {
            throw new RuntimeException("Contribution date is required");
        }
        if (details.getEmployeeShare() < 0
                || details.getEmployerShare() < 0
                || details.getVpf() < 0) {
            throw new RuntimeException("Contribution amounts cannot be negative");
        }
        double total = details.getEmployeeShare() + details.getEmployerShare() + details.getVpf();
        if (total <= 0) {
            throw new RuntimeException("Enter at least one contribution amount");
        }
        String type = details.getTransactionType();
        if (!PfConstants.EPF_TRANSFER_IN.equals(type) && !PfConstants.EPF_WITHDRAWAL.equals(type)) {
            type = PfConstants.EPF_CONTRIBUTION;
        }
        if (PfConstants.EPF_WITHDRAWAL.equals(type) && total > currentBalance(account)) {
            throw new RuntimeException("Withdrawal cannot be more than the EPF balance of "
                    + EpfCalculator.round2(currentBalance(account)));
        }

        EpfContribution row = new EpfContribution();
        row.setAccount(account);
        row.setContributionDate(details.getContributionDate());
        row.setTransactionType(type);
        row.setEmployeeShare(details.getEmployeeShare());
        row.setEmployerShare(details.getEmployerShare());
        row.setVpf(details.getVpf());
        row.setNotes(details.getNotes());
        return contributionRepository.save(row);
    }

    @Override
    @Transactional
    public void deleteContribution(Long id) {
        EpfContribution row = contributionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("EPF contribution not found with id " + id));
        requireOwner(row.getAccount());
        contributionRepository.delete(row);
    }

    @Override
    @Transactional
    public EpfSyncResult syncContributions() {
        EpfAccount account = requireAccount();
        List<EpfContribution> rows = contributions(account.getId());

        EpfContribution last = null;
        Set<LocalDate> existing = new HashSet<>();
        for (EpfContribution row : rows) {
            existing.add(row.getContributionDate());
            if (last == null
                    && PfConstants.EPF_CONTRIBUTION.equals(EpfCalculator.transactionType(row))) {
                last = row;
            }
        }
        if (last == null) {
            throw new RuntimeException("Log one contribution first, then sync");
        }

        LocalDate today = LocalDate.now();
        List<LocalDate> dates = EpfCalculator.monthlyDatesAfter(last.getContributionDate(), today);

        EpfSyncResult result = new EpfSyncResult();
        for (LocalDate date : dates) {
            if (existing.contains(date)) {
                continue;
            }
            EpfContribution row = new EpfContribution();
            row.setAccount(account);
            row.setContributionDate(date);
            row.setTransactionType(PfConstants.EPF_CONTRIBUTION);
            row.setEmployeeShare(last.getEmployeeShare());
            row.setEmployerShare(last.getEmployerShare());
            row.setVpf(last.getVpf());
            contributionRepository.save(row);

            if (result.getFirstDate() == null) {
                result.setFirstDate(date);
            }
            result.setLastDate(date);
            result.setAdded(result.getAdded() + 1);
        }
        return result;
    }

    /** Carried-forward balances plus every logged transaction. */
    private double currentBalance(EpfAccount account) {
        double total = account.getOpeningBalance();
        for (EpfContribution row : contributions(account.getId())) {
            total += PfConstants.EPF_WITHDRAWAL.equals(EpfCalculator.transactionType(row))
                    ? -row.getTotal() : row.getTotal();
        }
        return EpfCalculator.round2(total);
    }

    private List<EpfContribution> contributions(Long accountId) {
        return contributionRepository.findByAccount_IdOrderByContributionDateDesc(accountId);
    }

    private EpfAccount findAccount() {
        Client me = currentUserService.requireClient();
        List<EpfAccount> accounts =
                accountRepository.findByClientIdOrderByIdAsc(me.getId());
        return accounts.isEmpty() ? null : accounts.get(0);
    }

    private EpfAccount requireAccount() {
        EpfAccount account = findAccount();
        if (account == null) {
            throw new RuntimeException("Set up the EPF account first");
        }
        return account;
    }

    private void requireOwner(EpfAccount account) {
        Client me = currentUserService.requireClient();
        if (account == null || account.getClient() == null
                || !me.getId().equals(account.getClient().getId())) {
            throw new RuntimeException("EPF record not found");
        }
    }
}
