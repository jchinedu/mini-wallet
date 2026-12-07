package com.wallet_api.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ReconciliationResponse(
        UUID walletId,
        BigDecimal storedBalance,
        BigDecimal computedBalance,
        BigDecimal discrepancy,
        boolean reconciled,
        int transactionCount
) {
}
