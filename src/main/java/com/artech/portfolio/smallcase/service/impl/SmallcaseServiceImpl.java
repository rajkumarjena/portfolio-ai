package com.artech.portfolio.smallcase.service.impl;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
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
import java.util.List;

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
            int order = 0;
            for (String raw : request.getInvestors()) {
                String investorName = trimToNull(raw);
                if (investorName == null) {
                    continue;
                }
                boolean duplicate = false;
                for (SmallcaseInvestor existing :
                        investorRepository.findBySmallcase_IdOrderBySortOrderAscIdAsc(
                                smallcase.getId())) {
                    if (existing.getName() != null
                            && existing.getName().equalsIgnoreCase(investorName)) {
                        duplicate = true;
                        break;
                    }
                }
                if (duplicate) {
                    continue;
                }
                SmallcaseInvestor investor = new SmallcaseInvestor();
                investor.setSmallcase(smallcase);
                investor.setName(investorName);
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

        List<SmallcaseInvestorEdit> edits = request.getInvestors() == null
                ? List.of() : request.getInvestors();
        List<SmallcaseInvestor> existing =
                new ArrayList<>(investorRepository
                        .findBySmallcase_IdOrderBySortOrderAscIdAsc(smallcaseId));
        List<SmallcaseInvestor> kept = new ArrayList<>();
        for (SmallcaseInvestorEdit edit : edits) {
            if (edit == null || edit.getId() == null) {
                continue;
            }
            for (SmallcaseInvestor investor : existing) {
                if (investor.getId().equals(edit.getId()) && !kept.contains(investor)) {
                    kept.add(investor);
                    String newName = trimToNull(edit.getName());
                    if (newName != null) {
                        investor.setName(newName);
                    }
                    break;
                }
            }
        }
        // Investors removed from the form: delete only when no transaction uses
        // them, so past entries keep their investor name.
        for (SmallcaseInvestor investor : existing) {
            if (!kept.contains(investor)
                    && !transactionRepository.existsByInvestor_Id(investor.getId())) {
                investorRepository.delete(investor);
            }
        }
        List<SmallcaseInvestor> ordered = new ArrayList<>();
        for (SmallcaseInvestorEdit edit : edits) {
            if (edit == null) {
                continue;
            }
            String investorName = trimToNull(edit.getName());
            if (investorName == null) {
                continue;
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
                boolean duplicate = false;
                for (SmallcaseInvestor investor : existing) {
                    if (investor.getName() != null
                            && investor.getName().equalsIgnoreCase(investorName)
                            && !ordered.contains(investor)) {
                        duplicate = true;
                        break;
                    }
                }
                for (SmallcaseInvestor investor : ordered) {
                    if (investor.getName() != null
                            && investor.getName().equalsIgnoreCase(investorName)) {
                        duplicate = true;
                        break;
                    }
                }
                if (duplicate) {
                    continue;
                }
                found = new SmallcaseInvestor();
                found.setSmallcase(smallcase);
                found.setName(investorName);
            }
            boolean duplicateInOrdered = false;
            for (SmallcaseInvestor investor : ordered) {
                if (investor.getName() != null
                        && investor.getName().equalsIgnoreCase(found.getName())) {
                    duplicateInOrdered = true;
                    break;
                }
            }
            if (!duplicateInOrdered) {
                ordered.add(found);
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
        String name = request == null ? null : trimToNull(request.getName());
        if (name == null) {
            throw new IllegalArgumentException("Investor name is required");
        }
        if (investorRepository.existsBySmallcase_IdAndNameIgnoreCase(smallcaseId, name)) {
            throw new IllegalArgumentException("Investor already exists");
        }
        List<SmallcaseInvestor> existing =
                investorRepository.findBySmallcase_IdOrderBySortOrderAscIdAsc(smallcaseId);
        SmallcaseInvestor investor = new SmallcaseInvestor();
        investor.setSmallcase(smallcase);
        investor.setName(name);
        investor.setSortOrder(existing.size());
        investor = investorRepository.save(investor);
        SmallcaseInvestorView view = new SmallcaseInvestorView();
        view.setId(investor.getId());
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
