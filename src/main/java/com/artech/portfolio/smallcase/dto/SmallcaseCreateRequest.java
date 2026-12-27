package com.artech.portfolio.smallcase.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** SC_V3 #7: fields of the Smallcase Setup screen. */
@Data
public class SmallcaseCreateRequest {
    private String name;
    private String companyName;
    private String brokerName;
    private String dematAccountNumber;
    private String notes;
    private List<SmallcaseInvestorEdit> investors = new ArrayList<>();
}
