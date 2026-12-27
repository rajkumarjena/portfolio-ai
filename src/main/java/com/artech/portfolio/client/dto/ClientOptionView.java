package com.artech.portfolio.client.dto;

import lombok.Data;

/** One choice in an investor drop-down: the signed-in client or a family member. */
@Data
public class ClientOptionView {
    private Long id;
    private String name;
}
