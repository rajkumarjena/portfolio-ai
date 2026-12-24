package com.artech.portfolio.apy.service;

import com.artech.portfolio.apy.dto.ApyReport;
import com.artech.portfolio.apy.dto.ApyView;
import com.artech.portfolio.apy.entity.ApyAccount;

import java.time.LocalDate;

public interface ApyService {

    ApyView getView();

    ApyReport report(String financialYear, LocalDate from, LocalDate to);

    ApyAccount saveAccount(ApyAccount details);
}
