package com.wallet_api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record TransferRequest(
        @NotNull(message = "targetWalletId is required")
        UUID targetWalletId,

        @NotNull(message = "amount is required")
        BigDecimal amount,

        @Size(max = 255, message = "description must not exceed 255 characters")
        String description
) {
}
