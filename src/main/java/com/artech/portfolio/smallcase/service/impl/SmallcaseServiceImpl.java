package com.artech.portfolio.smallcase.service.impl;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.dto.ClientOptionView;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.client.util.FamilyClients;
import com.artech.portfolio.smallcase.dto.SmallcaseCreateRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseHeaderView;
import com.artech.portfolio.smallcase.dto.SmallcaseInvestorRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseInvestorSummaryView;
import com.artech.portfolio.smallcase.dto.SmallcaseInvestorView;
import com.artech.portfolio.smallcase.dto.SmallcaseListItem;
import com.artech.portfolio.smallcase.dto.SmallcaseRealizedRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseReportView;
import com.artech.portfolio.smallcase.dto.SmallcaseRowView;
import com.artech.portfolio.smallcase.dto.SmallcaseTotalsView;
import com.artech.portfolio.smallcase.dto.SmallcaseTransactionRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseUpdateRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseInvestorEdit;
import com.artech.portfolio.smallcase.dto.SmallcaseValuationRequest;
import com.artech.portfolio.smallcase.entity.Smallcase;
import com.artech.portfolio.smallcase.entity.SmallcaseInvestor;
import com.artech.portfolio.smallcase.entity.SmallcaseRealizedGain;
import com.artech.portfolio.smallcase.entity.SmallcaseTransaction;
import com.artech.portfolio.smallcase.entity.SmallcaseValuation;
import com.artech.portfolio.smallcase.repository.SmallcaseInvestorRepository;
import com.artech.portfolio.smallcase.repository.SmallcaseRealizedGainRepository;
import com.artech.portfolio.smallcase.repository.SmallcaseRepository;
import com.artech.portfolio.smallcase.repository.SmallcaseTransactionRepository;
import com.artech.portfolio.smallcase.repository.SmallcaseValuationRepository;
import com.artech.portfolio.smallcase.service.SmallcaseService;
import com.artech.portfolio.smallcase.util.SmallcaseCalculator;
import com.artech.portfolio.smallcase.util.SmallcaseInvestmentType;
import com.artech.portfolio.smallcase.util.SmallcaseRules;
import com.artech.portfolio.report.dto.InvestmentReportRowView;
import com.artech.portfolio.report.dto.InvestmentReportView;
import com.artech.portfolio.report.util.InvestmentReportCalculator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * SC_V1: one consolidated smallcase page for the signed-in client. Every
 * query and write is scoped to the client bound from the session, never to an
 * owner id sent in the request body.
 */
@Service
public class SmallcaseServiceImpl implements SmallcaseService {

    private static final DateTimeFormatter DISPLAY_DATE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final SmallcaseRepository smallcaseRepository;
    private final SmallcaseInvestorRepository investorRepository;
    private final SmallcaseTransactionRepository transactionRepository;
    private final SmallcaseValuationRepository valuationRepository;
    private final SmallcaseRealizedGainRepository realizedGainRepository;
    private final CurrentUserService currentUserService;
    private final Clock clock;

    public SmallcaseServiceImpl(SmallcaseRepository smallcaseRepository,
                                SmallcaseInvestorRepository investorRepository,
                                SmallcaseTransactionRepository transactionRepository,
                                SmallcaseValuationRepository valuationRepository,
                                SmallcaseRealizedGainRepository realizedGainRepository,
                                CurrentUserService currentUserService,
                                Clock clock) {
        this.smallcaseRepository = smallcaseRepository;
        this.investorRepository = investorRepository;
        this.transactionRepository = transactionRepository;
        this.valuationRepository = valuationRepository;
        this.realizedGainRepository = realizedGainRepository;
        this.currentUserService = currentUserService;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SmallcaseListItem> list() {
        Client me = currentUserService.requireClient();
        List<SmallcaseListItem> items = new ArrayList<>();
        for (Smallcase smallcase :
                smallcaseRepository.findByClientIdOrderByNameAscIdAsc(me.getId())) {
            items.add(item(smallcase));
        }
        return items;
    }

    @Override
    @Transactional
    public SmallcaseListItem create(SmallcaseCreateRequest request) {
        if (request == null || request.getName() == null || request.getName().isBlank()) {
            throw new IllegalArgumentException("Smallcase name is required");
        }
        Client me = currentUserService.requireClient();
        String name = request.getName().trim();
        for (Smallcase existing :
                smallcaseRepository.findByClientIdOrderByNameAscIdAsc(me.getId())) {
            if (existing.getName() != null && existing.getName().equalsIgnoreCase(name)) {
                throw new IllegalArgumentException("A smallcase with this name already exists");
            }
        }
        Smallcase smallcase = new Smallcase();
        smallcase.setClient(me);
        smallcase.setName(name);
        smallcase.setCompanyName(trimToNull(request.getCompanyName()));
        smallcase.setBrokerName(trimToNull(request.getBrokerName()));
        smallcase.setDematAccountNumber(trimToNull(request.getDematAccountNumber()));
        smallcase.setNotes(trimToNull(request.getNotes()));
        smallcase = smallcaseRepository.save(smallcase);

        if (request.getInvestors() != null) {
            Map<Long, Client> family = FamilyClients.options(me);
            Set<Long> seen = new HashSet<>();
            int order = 0;
            for (SmallcaseInvestorEdit edit : request.getInvestors()) {
                if (edit == null || edit.getClientId() == null) {
                    continue;
                }
                Client investorClient = FamilyClients.require(family, edit.getClientId());
                if (!seen.add(investorClient.getId())) {
                    throw new IllegalArgumentException("Each investor must be unique");
                }
                SmallcaseInvestor investor = new SmallcaseInvestor();
                investor.setSmallcase(smallcase);
                investor.setClient(investorClient);
                investor.setSortOrder(order++);
                investorRepository.save(investor);
            }
        }
        return item(smallcase);
    }

    @Override
    @Transactional
    public SmallcaseListItem update(Long smallcaseId, SmallcaseUpdateRequest request) {
        if (request == null || request.getName() == null || request.getName().isBlank()) {
            throw new IllegalArgumentException("Smallcase name is required");
        }
        Smallcase smallcase = owned(smallcaseId);
        String name = request.getName().trim();
        for (Smallcase existing :
                smallcaseRepository.findByClientIdOrderByNameAscIdAsc(
                        smallcase.getClient().getId())) {
            if (!existing.getId().equals(smallcaseId) && existing.getName() != null
                    && existing.getName().equalsIgnoreCase(name)) {
                throw new IllegalArgumentException("A smallcase with this name already exists");
            }
        }
        smallcase.setName(name);
        smallcase.setCompanyName(trimToNull(request.getCompanyName()));
        smallcase.setBrokerName(trimToNull(request.getBrokerName()));
        smallcase.setDematAccountNumber(trimToNull(request.getDematAccountNumber()));
        smallcase.setNotes(trimToNull(request.getNotes()));
        smallcase = smallcaseRepository.save(smallcase);

        Client me = currentUserService.requireClient();
        Map<Long, Client> family = FamilyClients.options(me);
        List<SmallcaseInvestorEdit> edits = request.getInvestors() == null
                ? List.of() : request.getInvestors();
        List<SmallcaseInvestor> existing =
                new ArrayList<>(investorRepository
                        .findBySmallcase_IdOrderBySortOrderAscIdAsc(smallcaseId));
        List<SmallcaseInvestor> ordered = new ArrayList<>();
        Set<Long> usedClientIds = new HashSet<>();
        for (SmallcaseInvestorEdit edit : edits) {
            if (edit == null || edit.getClientId() == null) {
                continue;
            }
            Client investorClient = FamilyClients.require(family, edit.getClientId());
            if (!usedClientIds.add(investorClient.getId())) {
                throw new IllegalArgumentException("Each investor must be unique");
            }
            SmallcaseInvestor found = null;
            if (edit.getId() != null) {
                for (SmallcaseInvestor investor : existing) {
                    if (investor.getId().equals(edit.getId())) {
                        found = investor;
                        break;
                    }
                }
            }
            if (found == null) {
                for (SmallcaseInvestor investor : existing) {
                    if (!ordered.contains(investor)
                            && investorClient.getId().equals(investor.getClientId())) {
                        found = investor;
                        break;
                    }
                }
            }
            if (found == null) {
                found = new SmallcaseInvestor();
                found.setSmallcase(smallcase);
            }
            found.setClient(investorClient);
            ordered.add(found);
        }
        // Investors removed from the form: delete only when no transaction uses
        // them, so past entries keep their investor reference.
        for (SmallcaseInvestor investor : existing) {
            if (!ordered.contains(investor)
                    && transactionRepository.countByInvestorId(investor.getId()) == 0) {
                investorRepository.delete(investor);
            }
        }
        int order = 0;
        for (SmallcaseInvestor investor : ordered) {
            investor.setSortOrder(order++);
            investorRepository.save(investor);
        }
        for (SmallcaseInvestor investor : existing) {
            if (!ordered.contains(investor)
                    && investorRepository.findById(investor.getId()).isPresent()) {
                investor.setSortOrder(order++);
                investorRepository.save(investor);
            }
        }
        return item(smallcase);
    }

    @Override
    @Transactional
    public SmallcaseInvestorView addInvestor(Long smallcaseId, SmallcaseInvestorRequest request) {
        Smallcase smallcase = owned(smallcaseId);
        Client me = currentUserService.requireClient();
        Map<Long, Client> family = FamilyClients.options(me);
        Client investorClient = FamilyClients.require(family,
                request == null ? null : request.getClientId());
        List<SmallcaseInvestor> existing =
                investorRepository.findBySmallcase_IdOrderBySortOrderAscIdAsc(smallcaseId);
        for (SmallcaseInvestor current : existing) {
            if (investorClient.getId().equals(current.getClientId())) {
                throw new IllegalArgumentException("Investor already exists");
            }
        }
        SmallcaseInvestor investor = new SmallcaseInvestor();
        investor.setSmallcase(smallcase);
        investor.setClient(investorClient);
        investor.setSortOrder(existing.size());
        investor = investorRepository.save(investor);
        SmallcaseInvestorView view = new SmallcaseInvestorView();
        view.setId(investor.getId());
        view.setClientId(investor.getClientId());
        view.setName(investor.getName());
        return view;
    }

    @Override
    @Transactional(readOnly = true)
    public SmallcaseReportView report(Long smallcaseId, LocalDate asOf) {
        Smallcase smallcase = owned(smallcaseId);
        LocalDate date = asOf == null ? LocalDate.now(clock) : asOf;
        return buildReport(smallcase, date);
    }

    @Override
    @Transactional
    public SmallcaseRowView addTransaction(Long smallcaseId, SmallcaseTransactionRequest request) {
        SmallcaseRules.validate(request);
        Smallcase smallcase = owned(smallcaseId);
        String type = SmallcaseRules.normalizeType(request.getInvestmentType());
        SmallcaseInvestor investor = resolveInvestor(smallcaseId, request, type);
        SmallcaseTransaction tx = new SmallcaseTransaction();
        tx.setSmallcase(smallcase);
        tx.setDeleted(false);
        tx.setCreatedAt(Instant.now());
        apply(tx, request, investor, type);
        return SmallcaseCalculator.row(transactionRepository.save(tx));
    }

    @Override
    @Transactional
    public SmallcaseRowView updateTransaction(Long smallcaseId, Long transactionId,
                                              SmallcaseTransactionRequest request) {
        SmallcaseRules.validate(request);
        owned(smallcaseId);
        SmallcaseTransaction tx = transactionRepository
                .findByIdAndSmallcase_IdAndDeletedFalse(transactionId, smallcaseId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found"));
        String type = SmallcaseRules.normalizeType(request.getInvestmentType());
        SmallcaseInvestor investor = resolveInvestor(smallcaseId, request, type);
        apply(tx, request, investor, type);
        return SmallcaseCalculator.row(transactionRepository.save(tx));
    }

    @Override
    @Transactional
    public void deleteTransaction(Long smallcaseId, Long transactionId) {
        owned(smallcaseId);
        SmallcaseTransaction tx = transactionRepository
                .findByIdAndSmallcase_IdAndDeletedFalse(transactionId, smallcaseId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found"));
        tx.setDeleted(true);
        tx.setUpdatedAt(Instant.now());
        transactionRepository.save(tx);
    }

    @Override
    @Transactional
    public SmallcaseReportView saveValuation(Long smallcaseId, SmallcaseValuationRequest request) {
        Smallcase smallcase = owned(smallcaseId);
        if (request == null || request.getInvestorId() == null) {
            throw new IllegalArgumentException("Investor is required");
        }
        SmallcaseInvestor investor = investor(smallcaseId, request.getInvestorId());
        if (request.getMarketValue() == null || request.getMarketValue().signum() < 0) {
            throw new IllegalArgumentException("Current value is required and cannot be negative");
        }
        LocalDate date = request.getAsOfDate() == null
                ? LocalDate.now(clock) : request.getAsOfDate();
        SmallcaseValuation valuation = valuationRepository
                .findBySmallcase_IdAndInvestor_IdAndAsOfDate(smallcaseId, investor.getId(), date)
                .orElseGet(SmallcaseValuation::new);
        valuation.setSmallcase(smallcase);
        valuation.setInvestor(investor);
        valuation.setAsOfDate(date);
        valuation.setMarketValue(money(request.getMarketValue()));
        valuation.setNotes(trimToNull(request.getNotes()));
        valuationRepository.save(valuation);
        return buildReport(smallcase, date);
    }

    @Override
    @Transactional
    public SmallcaseReportView saveRealizedGain(Long smallcaseId, SmallcaseRealizedRequest request) {
        Smallcase smallcase = owned(smallcaseId);
        if (request == null || request.getAmount() == null) {
            throw new IllegalArgumentException("Realized returns amount is required");
        }
        LocalDate date = request.getAsOfDate() == null
                ? LocalDate.now(clock) : request.getAsOfDate();
        smallcase.setRealizedReturns(money(request.getAmount()));
        smallcaseRepository.save(smallcase);
        SmallcaseRealizedGain gain = realizedGainRepository
                .findBySmallcase_IdAndAsOfDate(smallcaseId, date)
                .orElseGet(SmallcaseRealizedGain::new);
        gain.setSmallcase(smallcase);
        gain.setAsOfDate(date);
        gain.setAmount(money(request.getAmount()));
        gain.setNotes(trimToNull(request.getNotes()));
        realizedGainRepository.save(gain);
        return buildReport(smallcase, date);
    }

    @Override
    @Transactional
    public SmallcaseReportView saveCurrentReturns(Long smallcaseId, SmallcaseRealizedRequest request) {
        Smallcase smallcase = owned(smallcaseId);
        if (request == null || request.getAmount() == null) {
            throw new IllegalArgumentException("Current returns amount is required");
        }
        LocalDate date = request.getAsOfDate() == null
                ? LocalDate.now(clock) : request.getAsOfDate();
        smallcase.setCurrentReturns(money(request.getAmount()));
        smallcaseRepository.save(smallcase);
        return buildReport(smallcase, date);
    }

    @Override
    @Transactional(readOnly = true)
    public InvestmentReportView investmentReport(Long investorId, LocalDate from, LocalDate to) {
        Client me = currentUserService.requireClient();
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("From date cannot be after To date");
        }
        Map<Long, Client> family = FamilyClients.options(me);
        if (investorId != null && !family.containsKey(investorId)) {
            throw new IllegalArgumentException("Investor not found");
        }
        LocalDate asOf = to == null ? LocalDate.now(clock) : to;
        InvestmentReportView view = new InvestmentReportView();
        view.setFrom(from);
        view.setTo(to);
        view.setInvestorId(investorId);
        view.setInvestorName(investorId == null ? "All Investors"
                : FamilyClients.name(family, investorId, null));
        for (Client client : family.values()) {
            ClientOptionView option = new ClientOptionView();
            option.setId(client.getId());
            option.setName(client.getName());
            view.getInvestors().add(option);
        }
        List<InvestmentReportRowView> rows = new ArrayList<>();
        for (Smallcase smallcase :
                smallcaseRepository.findByClientIdOrderByNameAscIdAsc(me.getId())) {
            String schemeName = trimToNull(smallcase.getName()) == null
                    ? "Smallcase" : smallcase.getName();
            String details = trimToNull(smallcase.getCompanyName()) != null
                    ? smallcase.getCompanyName() : trimToNull(smallcase.getBrokerName());
            List<SmallcaseInvestor> investors =
                    investorRepository.findBySmallcase_IdOrderBySortOrderAscIdAsc(smallcase.getId());
            List<SmallcaseTransaction> txs = transactionRepository
                    .findBySmallcase_IdAndDeletedFalseOrderByInvestmentDateAscIdAsc(smallcase.getId());
            SmallcaseReportView report = SmallcaseCalculator.build(smallcase.getId(),
                    smallcase.getName(), investors, txs, smallcase.getRealizedReturns(),
                    smallcase.getCurrentReturns(), asOf);
            Map<Long, BigDecimal> summaryValue = new HashMap<>();
            for (SmallcaseInvestorSummaryView summary : report.getInvestorSummary()) {
                summaryValue.put(summary.getInvestorId(), InvestmentReportCalculator.nz(summary.getCurrentValue()));
            }
            Map<Long, BigDecimal> valuationValue = new HashMap<>();
            for (SmallcaseValuation valuation : valuationRepository
                    .findBySmallcase_IdOrderByAsOfDateDescIdDesc(smallcase.getId())) {
                Long invId = valuation.getInvestor() == null
                        ? null : valuation.getInvestor().getId();
                if (invId == null || valuation.getAsOfDate() == null
                        || valuation.getAsOfDate().isAfter(asOf)) {
                    continue;
                }
                valuationValue.putIfAbsent(invId, InvestmentReportCalculator.nz(valuation.getMarketValue()));
            }
            for (SmallcaseInvestor investor : investors) {
                Long invClientId = investor.getClientId();
                if (investorId != null && !investorId.equals(invClientId)) {
                    continue;
                }
                BigDecimal periodInvestment = BigDecimal.ZERO;
                BigDecimal totalUpToTo = BigDecimal.ZERO;
                LocalDate latestDate = null;
                for (SmallcaseTransaction tx : txs) {
                    if (!isInvestmentTransaction(tx) || tx.getInvestor() == null
                            || tx.getInvestor().getId() == null
                            || !tx.getInvestor().getId().equals(investor.getId())) {
                        continue;
                    }
                    LocalDate date = tx.getInvestmentDate();
                    BigDecimal cost = actualCost(tx);
                    if (date == null || !date.isAfter(asOf)) {
                        totalUpToTo = totalUpToTo.add(cost);
                    }
                    if (from != null && (date == null || date.isBefore(from))) {
                        continue;
                    }
                    if (to != null && date != null && date.isAfter(to)) {
                        continue;
                    }
                    periodInvestment = periodInvestment.add(cost);
                    if (date != null && (latestDate == null || date.isAfter(latestDate))) {
                        latestDate = date;
                    }
                }
                periodInvestment = InvestmentReportCalculator.nz(periodInvestment);
                totalUpToTo = InvestmentReportCalculator.nz(totalUpToTo);
                if (periodInvestment.signum() == 0) {
                    continue;
                }
                BigDecimal fullValue = valuationValue.containsKey(investor.getId())
                        ? valuationValue.get(investor.getId())
                        : summaryValue.getOrDefault(investor.getId(), BigDecimal.ZERO);
                BigDecimal allocated = totalUpToTo.signum() == 0 ? fullValue
                        : fullValue.multiply(periodInvestment)
                        .divide(totalUpToTo, 2, RoundingMode.HALF_UP);
                rows.add(InvestmentReportCalculator.row(latestDate, schemeName, details,
                        invClientId, FamilyClients.name(family, invClientId, investor.getName()),
                        periodInvestment, allocated));
            }
        }
        rows.sort(Comparator
                .comparing((InvestmentReportRowView r) -> r.getDate(),
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(r -> lower(r.getName()))
                .thenComparing(r -> lower(r.getInvestorName())));
        view.setRows(rows);
        InvestmentReportCalculator.summarize(view);
        return view;
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] excel(Long smallcaseId, LocalDate asOf) {
        SmallcaseReportView report = report(smallcaseId, asOf);
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Smallcase Report");
            int r = 0;
            sheet.createRow(r++).createCell(0).setCellValue(report.getName());
            sheet.createRow(r++).createCell(0)
                    .setCellValue("As of " + (report.getAsOf() == null
                            ? "" : DISPLAY_DATE.format(report.getAsOf())));
            r++;

            SmallcaseHeaderView header = report.getHeader();
            r = metric(sheet, r, "Realized Returns", header.getRealizedReturns());
            r = metric(sheet, r, "Current Returns", header.getCurrentReturns());
            r = metric(sheet, r, "Total Dividend", header.getTotalDividend());
            r = metric(sheet, r, "Total Returns", header.getTotalReturns());
            r = metric(sheet, r, "Total Current Investment", header.getCurrentInvestment());
            r = metric(sheet, r, "Current Value", header.getCurrentValue());
            r++;

            String[] columns = {"Invst. Date", "Name", "Type", "Amount",
                    "SMC Chg.", "Brokerage", "Actual Cost", "Current Investment"};
            Row head = sheet.createRow(r++);
            for (int i = 0; i < columns.length; i++) {
                head.createCell(i).setCellValue(columns[i]);
            }
            for (SmallcaseRowView row : report.getRows()) {
                Row excelRow = sheet.createRow(r++);
                excelRow.createCell(0).setCellValue(dateText(row.getInvestmentDate()));
                excelRow.createCell(1).setCellValue(nullToEmpty(row.getInvestorName()));
                excelRow.createCell(2).setCellValue(investmentTypeLabel(row.getInvestmentType()));
                number(excelRow, 3, row.getMoneyPutIn());
                number(excelRow, 4, row.getSmcCharge());
                number(excelRow, 5, row.getBrokerage());
                number(excelRow, 6, row.getActualCost());
                number(excelRow, 7, row.getCurrentInvestment());
            }

            r++;
            SmallcaseTotalsView totals = report.getTotals();
            r = metric(sheet, r, "Amount", totals.getMoneyPutIn());
            r = metric(sheet, r, "SMC Chg.", totals.getSmcCharge());
            r = metric(sheet, r, "Brokerage", totals.getBrokerage());
            r = metric(sheet, r, "Actual Cost", totals.getActualCost());
            r = metric(sheet, r, "Current Investment", totals.getCurrentInvestment());
            r = metric(sheet, r, "Total Dividend", totals.getTotalDividend());
            r++;

            String[] summaryColumns = {"Investor", "Amount", "SMC", "Brokerage",
                    "Actual Cost", "Current Invt.", "Current Invt + Return"};
            Row summaryHead = sheet.createRow(r++);
            for (int i = 0; i < summaryColumns.length; i++) {
                summaryHead.createCell(i).setCellValue(summaryColumns[i]);
            }
            List<SmallcaseInvestorSummaryView> summaryRows =
                    new ArrayList<>(report.getInvestorSummary());
            summaryRows.add(report.getGrandTotal());
            for (SmallcaseInvestorSummaryView summary : summaryRows) {
                Row excelRow = sheet.createRow(r++);
                excelRow.createCell(0).setCellValue(nullToEmpty(summary.getInvestorName()));
                number(excelRow, 1, summary.getMoneyPutIn());
                number(excelRow, 2, summary.getSmcCharge());
                number(excelRow, 3, summary.getBrokerage());
                number(excelRow, 4, summary.getActualCost());
                number(excelRow, 5, summary.getCurrentInvestment());
                number(excelRow, 6, summary.getCurrentValue());
            }
            for (int i = 0; i < columns.length; i++) {
                sheet.setColumnWidth(i, 18 * 256);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not build the Excel file", e);
        }
    }

    // ------------------------------------------------------------- helpers --

    private SmallcaseReportView buildReport(Smallcase smallcase, LocalDate asOf) {
        Long id = smallcase.getId();
        return SmallcaseCalculator.build(id, smallcase.getName(),
                investorRepository.findBySmallcase_IdOrderBySortOrderAscIdAsc(id),
                transactionRepository
                        .findBySmallcase_IdAndDeletedFalseOrderByInvestmentDateAscIdAsc(id),
                smallcase.getRealizedReturns(), smallcase.getCurrentReturns(), asOf);
    }

    private SmallcaseInvestor resolveInvestor(Long smallcaseId,
                                              SmallcaseTransactionRequest request, String type) {
        SmallcaseInvestmentType investmentType = SmallcaseInvestmentType.from(type);
        if (investmentType != null && !investmentType.requiresInvestor()) {
            return null;
        }
        return investor(smallcaseId, request.getInvestorId());
    }

    private Smallcase owned(Long smallcaseId) {
        Client me = currentUserService.requireClient();
        return smallcaseRepository.findByIdAndClientId(smallcaseId, me.getId())
                .orElseThrow(() -> new IllegalArgumentException("Smallcase not found"));
    }

    private SmallcaseInvestor investor(Long smallcaseId, Long investorId) {
        if (investorId == null) {
            throw new IllegalArgumentException("Investor is required");
        }
        return investorRepository.findByIdAndSmallcase_Id(investorId, smallcaseId)
                .orElseThrow(() -> new IllegalArgumentException("Investor not found in this smallcase"));
    }

    private SmallcaseListItem item(Smallcase smallcase) {
        SmallcaseListItem item = new SmallcaseListItem();
        item.setId(smallcase.getId());
        item.setName(smallcase.getName());
        item.setCompanyName(smallcase.getCompanyName());
        item.setBrokerName(smallcase.getBrokerName());
        item.setDematAccountNumber(smallcase.getDematAccountNumber());
        item.setNotes(smallcase.getNotes());
        for (SmallcaseInvestor investor :
                investorRepository.findBySmallcase_IdOrderBySortOrderAscIdAsc(smallcase.getId())) {
            SmallcaseInvestorView view = new SmallcaseInvestorView();
            view.setId(investor.getId());
            view.setClientId(investor.getClientId());
            view.setName(investor.getName());
            item.getInvestors().add(view);
        }
        return item;
    }

    private static void apply(SmallcaseTransaction tx, SmallcaseTransactionRequest req,
                              SmallcaseInvestor investor, String type) {
        SmallcaseInvestmentType investmentType = SmallcaseInvestmentType.from(type);
        boolean dividend = investmentType != null && investmentType.isDividend();
        tx.setInvestor(investor);
        tx.setInvestmentType(type);
        tx.setInvestmentDate(req.getInvestmentDate());
        tx.setMoneyPutIn(money(req.getMoneyPutIn()));
        tx.setSmcCharge(dividend ? null : money(req.getSmcCharge()));
        tx.setBrokerage(dividend ? null : money(req.getBrokerage()));
        // SC_V2: reinvest and dividend columns are removed from the grid.
        tx.setReinvestDate(null);
        tx.setReinvestAmount(null);
        tx.setCurrentInvestment(null);
        tx.setDividendDate(null);
        tx.setDividendAmount(null);
        tx.setNotes(trimToNull(req.getNotes()));
        tx.setUpdatedAt(Instant.now());
    }

    private static BigDecimal money(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }

    private static boolean isInvestmentTransaction(SmallcaseTransaction tx) {
        SmallcaseInvestmentType type = SmallcaseInvestmentType.from(tx.getInvestmentType());
        return type != null && type != SmallcaseInvestmentType.REBALANCE
                && type != SmallcaseInvestmentType.DIVIDEND;
    }

    private static BigDecimal actualCost(SmallcaseTransaction tx) {
        return InvestmentReportCalculator.nz(tx.getMoneyPutIn())
                .add(InvestmentReportCalculator.nz(tx.getSmcCharge()))
                .add(InvestmentReportCalculator.nz(tx.getBrokerage()));
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static int metric(Sheet sheet, int rowIndex, String label, BigDecimal value) {
        Row row = sheet.createRow(rowIndex);
        row.createCell(0).setCellValue(label);
        number(row, 1, value);
        return rowIndex + 1;
    }

    private static void number(Row row, int column, BigDecimal value) {
        if (value != null) {
            row.createCell(column).setCellValue(value.doubleValue());
        }
    }

    private static String investmentTypeLabel(String type) {
        if (type == null) {
            return "";
        }
        SmallcaseInvestmentType investmentType = SmallcaseInvestmentType.from(type);
        return investmentType == null ? type : investmentType.label();
    }

    private static String dateText(LocalDate date) {
        return date == null ? "" : DISPLAY_DATE.format(date);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
