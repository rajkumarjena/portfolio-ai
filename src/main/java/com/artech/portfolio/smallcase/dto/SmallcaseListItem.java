package com.artech.portfolio.smallcase.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SmallcaseListItem {
    private Long id;
    private String name;
    private String companyName;
    private String brokerName;
    private String dematAccountNumber;
    private String notes;
    private List<SmallcaseInvestorView> investors = new ArrayList<>();
}
