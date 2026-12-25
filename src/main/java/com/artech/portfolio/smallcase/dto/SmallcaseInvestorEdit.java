package com.artech.portfolio.smallcase.dto;

import lombok.Data;

/** SC_V4 #1: one investor row sent by the Smallcase Setup edit form. */
@Data
public class SmallcaseInvestorEdit {
    /** Existing investor id, or null for a newly added investor. */
    private Long id;
    private String name;
}
