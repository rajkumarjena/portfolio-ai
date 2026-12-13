package com.artech.portfolio.pf.service;

import com.artech.portfolio.pf.dto.EpfReport;
import com.artech.portfolio.pf.dto.EpfSyncResult;
import com.artech.portfolio.pf.dto.EpfView;
import com.artech.portfolio.pf.entity.EpfAccount;
import com.artech.portfolio.pf.entity.EpfContribution;
import com.artech.portfolio.pf.entity.EpfRate;

public interface EpfService {

    EpfView getView();

    EpfReport report(String financialYear);

    EpfAccount saveAccount(EpfAccount details);

    EpfRate saveRate(EpfRate details);

    void deleteRate(Long id);

    EpfContribution addContribution(EpfContribution details);

    void deleteContribution(Long id);

    EpfSyncResult syncContributions();
}
