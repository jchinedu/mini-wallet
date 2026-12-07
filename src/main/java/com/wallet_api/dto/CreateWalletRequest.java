package com.wallet_api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateWalletRequest(
        @NotBlank(message = "username is required")
        @Pattern(
                regexp = "^[A-Za-z0-9_]{3,30}$",
                message = "username must be 3-30 characters using letters, numbers, or underscores only"
        )
        String username,

        @NotBlank(message = "fullName is required")
        @Size(max = 120, message = "fullName must not exceed 120 characters")
        String fullName
) {
}
