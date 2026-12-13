package com.artech.portfolio.pf.dto;

import lombok.Data;

import java.time.LocalDate;

/**
 * FIX_INCOME_V1: what the sync button did - how many monthly contributions it
 * copied from the last logged month and the first and last dates it added.
 */
@Data
public class EpfSyncResult {

    private int added;
    private LocalDate firstDate;
    private LocalDate lastDate;
}
