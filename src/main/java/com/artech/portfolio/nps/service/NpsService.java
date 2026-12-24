package com.artech.portfolio.nps.service;

import com.artech.portfolio.nps.dto.NpsAccountRequest;
import com.artech.portfolio.nps.dto.NpsReport;
import com.artech.portfolio.nps.dto.NpsValuationRequest;
import com.artech.portfolio.nps.dto.NpsView;

import java.time.LocalDate;

public interface NpsService {

    NpsView getView();

    NpsReport report(LocalDate date, LocalDate targetDate);

    NpsReport report(LocalDate date, LocalDate targetDate, Double monthlyContribution);

    NpsView saveAccount(NpsAccountRequest details);

    NpsView saveValuation(NpsValuationRequest details);

    void deleteValuation(Long id);
}
