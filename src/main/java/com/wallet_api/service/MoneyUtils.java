package com.wallet_api.service;

import com.wallet_api.exception.BadRequestException;

import java.math.BigDecimal;

public final class MoneyUtils {

    public static final BigDecimal MAX_TRANSACTION_NAIRA = new BigDecimal("1000000");
    public static final long DAILY_DEBIT_LIMIT_KOBO = 20_000_000L; // ₦200,000.00

    private MoneyUtils() {
    }

    /**
     * Validates a Naira amount (positive, at most 2 decimal places, <= ₦1,000,000)
     * and converts it to exact kobo without rounding.
     */
    public static long toKobo(BigDecimal amount) {
        if (amount == null) {
            throw new BadRequestException("amount is required");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("amount must be greater than zero");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new BadRequestException("amount must have at most 2 decimal places");
        }
        if (amount.compareTo(MAX_TRANSACTION_NAIRA) > 0) {
            throw new BadRequestException("amount must not exceed ₦1,000,000 per transaction");
        }
        return amount.movePointRight(2).longValueExact();
    }

    public static BigDecimal toNaira(long kobo) {
        return BigDecimal.valueOf(kobo, 2);
    }
}
