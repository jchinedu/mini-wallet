package com.wallet_api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record DebitWalletRequest(
        @NotNull(message = "amount is required")
        BigDecimal amount,

        @NotBlank(message = "merchant is required")
        @Size(max = 120, message = "merchant must not exceed 120 characters")
        String merchant,

        @NotBlank(message = "cardLast4 is required")
        @Pattern(regexp = "^\\d{4}$", message = "cardLast4 must be exactly 4 digits")
        String cardLast4,

        @Size(max = 255, message = "description must not exceed 255 characters")
        String description
) {
}
