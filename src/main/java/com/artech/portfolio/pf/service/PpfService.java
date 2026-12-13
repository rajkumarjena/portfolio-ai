package com.artech.portfolio.pf.service;

import com.artech.portfolio.pf.dto.PpfForecast;
import com.artech.portfolio.pf.dto.PpfForecastRequest;
import com.artech.portfolio.pf.dto.PpfView;
import com.artech.portfolio.pf.entity.PpfAccount;
import com.artech.portfolio.pf.entity.PpfDeposit;
import com.artech.portfolio.pf.entity.PpfInterestCredit;

public interface PpfService {

    PpfView getView();

    PpfForecast forecast(PpfForecastRequest request);

    PpfAccount saveAccount(PpfAccount details);

    PpfDeposit addDeposit(PpfDeposit details);

    void deleteDeposit(Long id);

    PpfInterestCredit addInterestCredit(PpfInterestCredit details);

    void deleteInterestCredit(Long id);
}
