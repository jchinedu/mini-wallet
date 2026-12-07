package com.wallet_api.dto;

import com.wallet_api.entity.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransactionResponse(
        UUID id,
        UUID walletId,
        TransactionType type,
        BigDecimal amount,
        BigDecimal balanceAfter,
        String description,
        String merchant,
        String cardLast4,
        String idempotencyKey,
        Instant createdAt
) {
}
