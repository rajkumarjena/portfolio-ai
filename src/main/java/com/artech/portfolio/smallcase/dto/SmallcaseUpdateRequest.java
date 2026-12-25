package com.artech.portfolio.smallcase.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** SC_V4 #1: edit an existing smallcase scheme from the Smallcase Setup screen. */
@Data
public class SmallcaseUpdateRequest {
    private String name;
    private String companyName;
    private String brokerName;
    private String dematAccountNumber;
    private String notes;
    private List<SmallcaseInvestorEdit> investors = new ArrayList<>();
}
