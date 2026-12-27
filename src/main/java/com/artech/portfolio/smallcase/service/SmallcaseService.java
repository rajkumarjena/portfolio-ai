package com.artech.portfolio.smallcase.service;

import com.artech.portfolio.smallcase.dto.SmallcaseCreateRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseInvestorRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseInvestorView;
import com.artech.portfolio.smallcase.dto.SmallcaseListItem;
import com.artech.portfolio.smallcase.dto.SmallcaseRealizedRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseReportView;
import com.artech.portfolio.smallcase.dto.SmallcaseRowView;
import com.artech.portfolio.smallcase.dto.SmallcaseTransactionRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseUpdateRequest;
import com.artech.portfolio.smallcase.dto.SmallcaseValuationRequest;
import com.artech.portfolio.report.dto.InvestmentReportView;

import java.time.LocalDate;
import java.util.List;

/** SC_V1: single-page smallcase entry and report for the signed-in client. */
public interface SmallcaseService {

    List<SmallcaseListItem> list();

    SmallcaseListItem create(SmallcaseCreateRequest request);

    /** SC_V4 #1: edit an existing scheme (name, company, investors, notes, ...). */
    SmallcaseListItem update(Long smallcaseId, SmallcaseUpdateRequest request);

    SmallcaseInvestorView addInvestor(Long smallcaseId, SmallcaseInvestorRequest request);

    SmallcaseReportView report(Long smallcaseId, LocalDate asOf);

    SmallcaseRowView addTransaction(Long smallcaseId, SmallcaseTransactionRequest request);

    SmallcaseRowView updateTransaction(Long smallcaseId, Long transactionId,
                                       SmallcaseTransactionRequest request);

    void deleteTransaction(Long smallcaseId, Long transactionId);

    SmallcaseReportView saveValuation(Long smallcaseId, SmallcaseValuationRequest request);

    SmallcaseReportView saveRealizedGain(Long smallcaseId, SmallcaseRealizedRequest request);

    SmallcaseReportView saveCurrentReturns(Long smallcaseId, SmallcaseRealizedRequest request);

    byte[] excel(Long smallcaseId, LocalDate asOf);

    /** SHARE_V4 #5: investment vs current value report, filtered by investor and date range. */
    InvestmentReportView investmentReport(Long investorId, LocalDate from, LocalDate to);
}
