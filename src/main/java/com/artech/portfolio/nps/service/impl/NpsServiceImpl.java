package com.artech.portfolio.nps.service.impl;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.nps.dto.NpsAccountRequest;
import com.artech.portfolio.nps.dto.NpsReport;
import com.artech.portfolio.nps.dto.NpsValuationRequest;
import com.artech.portfolio.nps.dto.NpsView;
import com.artech.portfolio.nps.entity.NpsAccount;
import com.artech.portfolio.nps.entity.NpsScheme;
import com.artech.portfolio.nps.entity.NpsValuation;
import com.artech.portfolio.nps.entity.NpsValuationLine;
import com.artech.portfolio.nps.repository.NpsAccountRepository;
import com.artech.portfolio.nps.repository.NpsSchemeRepository;
import com.artech.portfolio.nps.repository.NpsValuationLineRepository;
import com.artech.portfolio.nps.repository.NpsValuationRepository;
import com.artech.portfolio.nps.service.NpsService;
import com.artech.portfolio.nps.util.NpsCalculator;
import com.artech.portfolio.nps.util.NpsConstants;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * APY-NPS.md 2-9: tracks one National Pension System Tier I account per signed
 * in client, with the schemes and their contribution %, and the recorded
 * valuation dates (units and NAV per scheme). Every write binds the account
 * from the session - a request never supplies an owner.
 */
@Service
public class NpsServiceImpl implements NpsService {

    private final NpsAccountRepository accountRepository;
    private final NpsSchemeRepository schemeRepository;
    private final NpsValuationRepository valuationRepository;
    private final NpsValuationLineRepository lineRepository;
    private final CurrentUserService currentUserService;

    public NpsServiceImpl(NpsAccountRepository accountRepository,
                          NpsSchemeRepository schemeRepository,
                          NpsValuationRepository valuationRepository,
                          NpsValuationLineRepository lineRepository,
                          CurrentUserService currentUserService) {
        this.accountRepository = accountRepository;
        this.schemeRepository = schemeRepository;
        this.valuationRepository = valuationRepository;
        this.lineRepository = lineRepository;
        this.currentUserService = currentUserService;
    }

    @Override
    @Transactional(readOnly = true)
    public NpsView getView() {
        NpsView view = new NpsView();
        NpsAccount account = findAccount();
        if (account == null) {
            return view;
        }
        view.setConfigured(true);
        view.setPran(account.getPran());
        view.setPranGeneratedDate(account.getPranGeneratedDate());
        view.setMemberName(account.getMemberName());
        view.setPopName(account.getPopName());
        view.setPopRegNo(account.getPopRegNo());
        view.setCorporateName(account.getCorporateName());
        view.setCorporateNo(account.getCorporateNo());
        view.setTierStatus(account.getTierStatus());
        view.setInvestmentOption(account.getInvestmentOption());
        view.setNomineeName(account.getNomineeName());
        view.setNomineePercentage(account.getNomineePercentage());
        view.setMonthlyContribution(account.getMonthlyContribution());
        view.setContributionStartDate(account.getContributionStartDate());
        view.setXirrPercent(account.getXirrPercent());
        view.setNotes(account.getNotes());

        List<NpsScheme> schemes =
                schemeRepository.findByAccount_IdOrderBySortOrderAscIdAsc(account.getId());
        view.setSchemes(schemes);
        Map<Long, String> schemeNames = new HashMap<>();
        for (NpsScheme scheme : schemes) {
            schemeNames.put(scheme.getId(), scheme.getSchemeName());
        }

        Map<Long, List<NpsValuationLine>> linesByValuation = linesByValuation(account.getId());
        for (NpsValuation valuation : valuations(account.getId())) {
            NpsView.ValuationRow row = new NpsView.ValuationRow();
            row.setId(valuation.getId());
            row.setValuationDate(valuation.getValuationDate());
            row.setTotalContribution(valuation.getTotalContribution());
            row.setNotes(valuation.getNotes());
            double total = 0;
            for (NpsValuationLine line : linesByValuation.getOrDefault(
                    valuation.getId(), List.of())) {
                NpsView.LineRow lineRow = new NpsView.LineRow();
                lineRow.setSchemeId(line.getSchemeId());
                lineRow.setSchemeName(schemeNames.get(line.getSchemeId()));
                lineRow.setUnits(line.getUnits());
                lineRow.setNav(line.getNav());
                lineRow.setValue(NpsCalculator.round2(line.getUnits() * line.getNav()));
                // Sum the rounded scheme values, the way the statement prints the total.
                total += lineRow.getValue();
                row.getLines().add(lineRow);
            }
            row.setValue(NpsCalculator.round2(total));
            view.getValuations().add(row);
        }
        return view;
    }

    @Override
    @Transactional(readOnly = true)
    public NpsReport report(LocalDate date, LocalDate targetDate) {
        return report(date, targetDate, null);
    }

    @Override
    @Transactional(readOnly = true)
    public NpsReport report(LocalDate date, LocalDate targetDate, Double monthlyContribution) {
        NpsAccount account = findAccount();
        if (account == null) {
            return new NpsReport();
        }
        LocalDate today = LocalDate.now();
        if (date != null && date.isAfter(today)) {
            throw new RuntimeException("Report date cannot be after today");
        }
        if (monthlyContribution != null && monthlyContribution < 0) {
            throw new RuntimeException("Projection monthly amount cannot be negative");
        }
        List<NpsScheme> schemes =
                schemeRepository.findByAccount_IdOrderBySortOrderAscIdAsc(account.getId());
        Map<Long, List<NpsValuationLine>> linesByValuation = linesByValuation(account.getId());

        List<NpsCalculator.Snapshot> snapshots = new ArrayList<>();
        for (NpsValuation valuation : valuations(account.getId())) {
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
        return NpsCalculator.report(account, schemes, snapshots, date, targetDate, today,
                monthlyContribution);
    }

    @Override
    @Transactional
    public NpsView saveAccount(NpsAccountRequest details) {
        if (details.getPran() == null || details.getPran().isBlank()) {
            throw new RuntimeException("PRAN is required");
        }
        if (details.getMonthlyContribution() <= 0) {
            throw new RuntimeException("Monthly NPS amount must be more than zero");
        }
        if (details.getContributionStartDate() == null) {
            throw new RuntimeException("Contribution start date is required");
        }
        if (details.getXirrPercent() <= -100 || details.getXirrPercent() > 100) {
            throw new RuntimeException("XIRR % must be between -100 and 100");
        }

        List<NpsAccountRequest.SchemeRequest> inputs = validatedSchemes(details.getSchemes());
        Client me = currentUserService.requireClient();
        NpsAccount account = findAccount();
        if (account == null) {
            account = new NpsAccount();
            account.setClient(me);
        }
        account.setPran(details.getPran().trim());
        account.setPranGeneratedDate(details.getPranGeneratedDate());
        account.setPopName(blankToDefault(details.getPopName(), NpsConstants.DEFAULT_POP_NAME));
        account.setPopRegNo(blankToDefault(details.getPopRegNo(), NpsConstants.DEFAULT_POP_REG_NO));
        account.setCorporateName(details.getCorporateName());
        account.setCorporateNo(details.getCorporateNo());
        account.setTierStatus(blankToDefault(details.getTierStatus(), NpsConstants.DEFAULT_TIER_STATUS));
        account.setInvestmentOption(blankToDefault(details.getInvestmentOption(),
                NpsConstants.DEFAULT_INVESTMENT_OPTION));
        account.setNomineeName(details.getNomineeName());
        account.setNomineePercentage(details.getNomineePercentage());
        account.setMonthlyContribution(details.getMonthlyContribution());
        account.setContributionStartDate(details.getContributionStartDate());
        account.setXirrPercent(details.getXirrPercent());
        account.setNotes(details.getNotes());
        account = accountRepository.save(account);

        saveSchemes(account, inputs);
        return getView();
    }

    private List<NpsAccountRequest.SchemeRequest> validatedSchemes(
            List<NpsAccountRequest.SchemeRequest> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            throw new RuntimeException("Add at least one NPS scheme with its contribution %");
        }
        List<NpsAccountRequest.SchemeRequest> cleaned = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        double sum = 0;
        for (NpsAccountRequest.SchemeRequest input : inputs) {
            if (input == null || input.getSchemeName() == null
                    || input.getSchemeName().isBlank()) {
                throw new RuntimeException("Scheme name is required for every scheme");
            }
            String name = input.getSchemeName().trim();
            if (!seen.add(name.toLowerCase(Locale.ROOT))) {
                throw new RuntimeException("Scheme '" + name + "' is listed more than once");
            }
            if (input.getContributionPercent() <= 0 || input.getContributionPercent() > 100) {
                throw new RuntimeException("Contribution % of '" + name
                        + "' must be between 0 and 100");
            }
            NpsAccountRequest.SchemeRequest row = new NpsAccountRequest.SchemeRequest();
            row.setSchemeName(name);
            row.setContributionPercent(input.getContributionPercent());
            cleaned.add(row);
            sum += input.getContributionPercent();
        }
        if (Math.abs(sum - 100.0) > 0.01) {
            throw new RuntimeException("Scheme contribution % must add up to 100 (now "
                    + NpsCalculator.round2(sum) + ")");
        }
        return cleaned;
    }

    private void saveSchemes(NpsAccount account, List<NpsAccountRequest.SchemeRequest> inputs) {
        List<NpsScheme> existing =
                schemeRepository.findByAccount_IdOrderBySortOrderAscIdAsc(account.getId());
        Map<String, NpsScheme> byName = new LinkedHashMap<>();
        for (NpsScheme row : existing) {
            byName.put(row.getSchemeName().toLowerCase(Locale.ROOT), row);
        }
        int order = 0;
        for (NpsAccountRequest.SchemeRequest input : inputs) {
            NpsScheme row = byName.remove(input.getSchemeName().toLowerCase(Locale.ROOT));
            if (row == null) {
                row = new NpsScheme();
                row.setAccount(account);
            }
            row.setSchemeName(input.getSchemeName());
            row.setContributionPercent(input.getContributionPercent());
            row.setSortOrder(order++);
            schemeRepository.save(row);
        }
        // A scheme that has recorded valuations cannot be dropped silently.
        for (NpsScheme row : byName.values()) {
            if (lineRepository.existsByScheme_Id(row.getId())) {
                throw new RuntimeException("Scheme '" + row.getSchemeName()
                        + "' has recorded valuations; keep it or delete those valuations first");
            }
            schemeRepository.delete(row);
        }
    }

    @Override
    @Transactional
    public NpsView saveValuation(NpsValuationRequest details) {
        NpsAccount account = requireAccount();
        if (details.getValuationDate() == null) {
            throw new RuntimeException("Valuation date is required");
        }
        if (details.getValuationDate().isAfter(LocalDate.now())) {
            throw new RuntimeException("Valuation date cannot be after today");
        }
        if (details.getTotalContribution() < 0) {
            throw new RuntimeException("Total contribution cannot be negative");
        }
        List<NpsScheme> schemes =
                schemeRepository.findByAccount_IdOrderBySortOrderAscIdAsc(account.getId());
        if (schemes.isEmpty()) {
            throw new RuntimeException("Set up the NPS schemes first, then record a valuation");
        }
        Map<Long, NpsScheme> schemeById = new HashMap<>();
        for (NpsScheme scheme : schemes) {
            schemeById.put(scheme.getId(), scheme);
        }

        Map<Long, NpsValuationRequest.Line> linesByScheme = new HashMap<>();
        for (NpsValuationRequest.Line line : details.getLines() == null
                ? List.<NpsValuationRequest.Line>of() : details.getLines()) {
            if (line == null || line.getSchemeId() == null) {
                continue;
            }
            if (!schemeById.containsKey(line.getSchemeId())) {
                throw new RuntimeException("Scheme does not belong to this NPS account");
            }
            linesByScheme.put(line.getSchemeId(), line);
        }

        for (NpsScheme scheme : schemes) {
            NpsValuationRequest.Line line = linesByScheme.get(scheme.getId());
            if (line == null) {
                throw new RuntimeException("Enter units and NAV for " + scheme.getSchemeName());
            }
            if (line.getUnits() < 0) {
                throw new RuntimeException("Units cannot be negative for " + scheme.getSchemeName());
            }
            if (line.getNav() <= 0) {
                throw new RuntimeException("NAV must be more than zero for " + scheme.getSchemeName());
            }
        }

        NpsValuation valuation = valuationRepository
                .findByAccount_IdAndValuationDate(account.getId(), details.getValuationDate())
                .orElseGet(NpsValuation::new);
        boolean existing = valuation.getId() != null;
        valuation.setAccount(account);
        valuation.setValuationDate(details.getValuationDate());
        valuation.setTotalContribution(details.getTotalContribution());
        valuation.setNotes(details.getNotes());
        valuation = valuationRepository.save(valuation);

        if (existing) {
            lineRepository.deleteAll(lineRepository.findByValuation_Id(valuation.getId()));
        }
        for (NpsScheme scheme : schemes) {
            NpsValuationRequest.Line line = linesByScheme.get(scheme.getId());
            NpsValuationLine row = new NpsValuationLine();
            row.setValuation(valuation);
            row.setScheme(scheme);
            row.setUnits(line.getUnits());
            row.setNav(line.getNav());
            lineRepository.save(row);
        }
        return getView();
    }

    @Override
    @Transactional
    public void deleteValuation(Long id) {
        NpsValuation valuation = valuationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("NPS valuation not found with id " + id));
        requireOwner(valuation.getAccount());
        lineRepository.deleteAll(lineRepository.findByValuation_Id(valuation.getId()));
        valuationRepository.delete(valuation);
    }

    private Map<Long, List<NpsValuationLine>> linesByValuation(Long accountId) {
        Map<Long, List<NpsValuationLine>> grouped = new HashMap<>();
        for (NpsValuationLine line : lineRepository.findByValuation_Account_Id(accountId)) {
            grouped.computeIfAbsent(line.getValuation().getId(), key -> new ArrayList<>()).add(line);
        }
        return grouped;
    }

    private List<NpsValuation> valuations(Long accountId) {
        return valuationRepository.findByAccount_IdOrderByValuationDateDescIdDesc(accountId);
    }

    private String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private NpsAccount findAccount() {
        Client me = currentUserService.requireClient();
        List<NpsAccount> accounts = accountRepository.findByClientIdOrderByIdAsc(me.getId());
        return accounts.isEmpty() ? null : accounts.get(0);
    }

    private NpsAccount requireAccount() {
        NpsAccount account = findAccount();
        if (account == null) {
            throw new RuntimeException("Set up the NPS account first");
        }
        return account;
    }

    private void requireOwner(NpsAccount account) {
        Client me = currentUserService.requireClient();
        if (account == null || account.getClient() == null
                || !me.getId().equals(account.getClient().getId())) {
            throw new RuntimeException("NPS record not found");
        }
    }
}
