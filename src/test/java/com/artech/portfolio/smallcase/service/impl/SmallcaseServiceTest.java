package com.artech.portfolio.smallcase.service.impl;

import com.artech.portfolio.auth.service.CurrentUserService;
import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.smallcase.dto.SmallcaseRealizedRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseReportView;
import com.artech.portfolio.smallcase.dto.SmallcaseRowView;
import com.artech.portfolio.smallcase.dto.SmallcaseTransactionRequest;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** SC_V1 section 6: save, edit, soft delete, ownership and as-of behaviour. */
class SmallcaseServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);
    private static final ZoneId ZONE = ZoneId.systemDefault();

    private SmallcaseRepository smallcaseRepository;
    private SmallcaseInvestorRepository investorRepository;
    private SmallcaseTransactionRepository transactionRepository;
    private SmallcaseValuationRepository valuationRepository;
    private SmallcaseRealizedGainRepository realizedGainRepository;
    private SmallcaseServiceImpl service;

    private Smallcase smallcase;
    private SmallcaseInvestor raj;

    @BeforeEach
    void setUp() {
        smallcaseRepository = mock(SmallcaseRepository.class);
        investorRepository = mock(SmallcaseInvestorRepository.class);
        transactionRepository = mock(SmallcaseTransactionRepository.class);
        valuationRepository = mock(SmallcaseValuationRepository.class);
        realizedGainRepository = mock(SmallcaseRealizedGainRepository.class);
        CurrentUserService currentUserService = mock(CurrentUserService.class);

        Client me = new Client();
        me.setId(1L);
        me.setName("Ramesh Kumar");
        when(currentUserService.requireClient()).thenReturn(me);

        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZONE).toInstant(), ZONE);
        service = new SmallcaseServiceImpl(smallcaseRepository, investorRepository,
                transactionRepository, valuationRepository, realizedGainRepository,
                currentUserService, clock);

        smallcase = new Smallcase();
        smallcase.setId(5L);
        smallcase.setName("Flagship");
        smallcase.setClient(me);
        Client rajClient = new Client();
        rajClient.setId(8L);
        rajClient.setName("Raj");
        raj = new SmallcaseInvestor();
        raj.setId(7L);
        raj.setClient(rajClient);
        raj.setSmallcase(smallcase);

        when(smallcaseRepository.findByIdAndClientId(5L, 1L)).thenReturn(Optional.of(smallcase));
        when(investorRepository.findByIdAndSmallcase_Id(7L, 5L)).thenReturn(Optional.of(raj));
        when(investorRepository.findBySmallcase_IdOrderBySortOrderAscIdAsc(5L))
                .thenReturn(List.of(raj));
        when(transactionRepository
                .findBySmallcase_IdAndDeletedFalseOrderByInvestmentDateAscIdAsc(5L))
                .thenReturn(List.of());
        when(valuationRepository.findBySmallcase_IdOrderByAsOfDateDescIdDesc(5L))
                .thenReturn(List.of());
        when(realizedGainRepository.findBySmallcase_IdOrderByAsOfDateDescIdDesc(5L))
                .thenReturn(List.of());
    }

    @Test
    void addTransactionPersistsFieldsAndCalculatesActualCost() {
        when(transactionRepository.save(any(SmallcaseTransaction.class))).thenAnswer(inv -> {
            SmallcaseTransaction tx = inv.getArgument(0);
            tx.setId(11L);
            return tx;
        });
        SmallcaseTransactionRequest request = new SmallcaseTransactionRequest();
        request.setInvestorId(7L);
        request.setInvestmentDate(LocalDate.of(2024, 5, 31));
        request.setMoneyPutIn(new BigDecimal("7600"));
        request.setSmcCharge(new BigDecimal("10"));
        request.setBrokerage(new BigDecimal("10"));
        request.setInvestmentType("sip");

        SmallcaseRowView row = service.addTransaction(5L, request);

        assertEquals(11L, row.getId());
        assertEquals("Raj", row.getInvestorName());
        assertEquals(new BigDecimal("7620.00"), row.getActualCost());
        assertEquals("SIP", row.getInvestmentType());
        verify(transactionRepository).save(any(SmallcaseTransaction.class));
    }

    @Test
    void invalidRowIsRejectedBeforeAnyWrite() {
        SmallcaseTransactionRequest request = new SmallcaseTransactionRequest();
        request.setInvestorId(7L);
        request.setMoneyPutIn(new BigDecimal("-114"));
        request.setInvestmentType("SIP");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.addTransaction(5L, request));
        assertTrue(ex.getMessage().contains("cannot be negative"));
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void dividendRowHasNoInvestorAndNoCharges() {
        when(transactionRepository.save(any(SmallcaseTransaction.class))).thenAnswer(inv -> {
            SmallcaseTransaction tx = inv.getArgument(0);
            tx.setId(13L);
            return tx;
        });
        SmallcaseTransactionRequest request = new SmallcaseTransactionRequest();
        request.setInvestmentType("dividend");
        request.setInvestmentDate(LocalDate.of(2026, 1, 2));
        request.setMoneyPutIn(new BigDecimal("500"));
        request.setSmcCharge(new BigDecimal("10"));
        request.setBrokerage(new BigDecimal("10"));

        SmallcaseRowView row = service.addTransaction(5L, request);

        assertEquals("DIVIDEND", row.getInvestmentType());
        assertEquals(null, row.getInvestorId());
        assertEquals(new BigDecimal("500.00"), row.getActualCost());
    }

    @Test
    void updateEditsRowInPlaceAndDeleteIsSoftDelete() {
        SmallcaseTransaction existing = new SmallcaseTransaction();
        existing.setId(12L);
        existing.setSmallcase(smallcase);
        existing.setInvestor(raj);
        when(transactionRepository.findByIdAndSmallcase_IdAndDeletedFalse(12L, 5L))
                .thenReturn(Optional.of(existing));
        when(transactionRepository.save(any(SmallcaseTransaction.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        SmallcaseTransactionRequest request = new SmallcaseTransactionRequest();
        request.setInvestorId(7L);
        request.setInvestmentDate(LocalDate.of(2026, 1, 2));
        request.setMoneyPutIn(new BigDecimal("19859"));
        request.setInvestmentType("NEW_INVESTMENT");

        SmallcaseRowView row = service.updateTransaction(5L, 12L, request);
        assertEquals(12L, row.getId());
        assertEquals(new BigDecimal("19859.00"), row.getMoneyPutIn());
        assertNotNull(existing.getUpdatedAt());

        service.deleteTransaction(5L, 12L);
        assertTrue(existing.isDeleted());
        verify(transactionRepository, org.mockito.Mockito.times(2)).save(existing);
    }

    @Test
    void anotherClientsSmallcaseIsNotFound() {
        when(smallcaseRepository.findByIdAndClientId(99L, 1L)).thenReturn(Optional.empty());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.report(99L, null));
        assertTrue(ex.getMessage().contains("not found"));
    }

    @Test
    void valuationUpsertUsesTodayWhenDateIsMissingAndReturnsReport() {
        SmallcaseValuation existing = new SmallcaseValuation();
        existing.setId(20L);
        existing.setSmallcase(smallcase);
        existing.setInvestor(raj);
        existing.setAsOfDate(TODAY);
        when(valuationRepository.findBySmallcase_IdAndInvestor_IdAndAsOfDate(5L, 7L, TODAY))
                .thenReturn(Optional.of(existing));
        when(valuationRepository.save(any(SmallcaseValuation.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        SmallcaseValuationRequest request = new SmallcaseValuationRequest();
        request.setInvestorId(7L);
        request.setMarketValue(new BigDecimal("438211"));

        SmallcaseReportView report = service.saveValuation(5L, request);

        assertEquals(TODAY, existing.getAsOfDate());
        assertEquals(new BigDecimal("438211.00"), existing.getMarketValue());
        assertEquals(7L, report.getInvestors().get(0).getId());
        assertTrue(report.getInvestorSummary().isEmpty());
        assertEquals(TODAY, report.getAsOf());
    }

    @Test
    void realizedGainIsStoredAgainstTheAsOfDate() {
        when(realizedGainRepository.findBySmallcase_IdAndAsOfDate(5L, TODAY))
                .thenReturn(Optional.empty());
        when(realizedGainRepository.save(any(SmallcaseRealizedGain.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        SmallcaseRealizedRequest request = new SmallcaseRealizedRequest();
        request.setAmount(new BigDecimal("87045"));

        SmallcaseReportView report = service.saveRealizedGain(5L, request);

        assertEquals(new BigDecimal("87045.00"), report.getHeader().getRealizedReturns());
        verify(realizedGainRepository).save(any(SmallcaseRealizedGain.class));
    }

    @Test
    void currentReturnsIsStoredOnTheSmallcaseAndUsedByHeader() {
        SmallcaseRealizedRequest request = new SmallcaseRealizedRequest();
        request.setAmount(new BigDecimal("94323"));

        SmallcaseReportView report = service.saveCurrentReturns(5L, request);

        assertEquals(new BigDecimal("94323.00"), report.getHeader().getCurrentReturns());
        assertEquals(new BigDecimal("94323.00"), report.getHeader().getCurrentValue());
    }
}
