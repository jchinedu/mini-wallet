package com.wallet_api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record WalletResponse(
        UUID id,
        String username,
        String fullName,
        BigDecimal balance,
        String currency,
        Instant createdAt
) {
}
