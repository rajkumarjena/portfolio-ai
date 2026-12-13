package com.artech.portfolio.pf.service;

import com.artech.portfolio.pf.dto.PfForecast;
import com.artech.portfolio.pf.dto.PfForecastRequest;
import com.artech.portfolio.pf.dto.PpfReport;
import com.artech.portfolio.pf.dto.PpfView;
import com.artech.portfolio.pf.entity.PpfAccount;
import com.artech.portfolio.pf.entity.PpfDeposit;
import com.artech.portfolio.pf.entity.PpfRate;

public interface PpfService {

    PpfView getView();

    PpfReport report(String financialYear);

    PfForecast forecast(PfForecastRequest request);

    PpfAccount saveAccount(PpfAccount details);

    PpfRate saveRate(PpfRate details);

    void deleteRate(Long id);

    PpfDeposit addDeposit(PpfDeposit details);

    void deleteDeposit(Long id);
}
