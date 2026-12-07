package com.wallet_api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record FundWalletRequest(
        @NotNull(message = "amount is required")
        BigDecimal amount,

        @Size(max = 255, message = "description must not exceed 255 characters")
        String description
) {
}
