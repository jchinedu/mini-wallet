package com.wallet_api.service;

import com.wallet_api.dto.TransactionResponse;
import com.wallet_api.dto.WalletResponse;
import com.wallet_api.entity.Transaction;
import com.wallet_api.entity.Wallet;

public final class WalletMapper {

    private WalletMapper() {
    }

    public static WalletResponse toWalletResponse(Wallet wallet) {
        return new WalletResponse(
                wallet.getId(),
                wallet.getUsername(),
                wallet.getFullName(),
                MoneyUtils.toNaira(wallet.getBalanceKobo()),
                wallet.getCurrency(),
                wallet.getCreatedAt()
        );
    }

    public static TransactionResponse toTransactionResponse(Transaction tx) {
        return new TransactionResponse(
                tx.getId(),
                tx.getWalletId(),
                tx.getType(),
                MoneyUtils.toNaira(tx.getAmountKobo()),
                MoneyUtils.toNaira(tx.getBalanceAfterKobo()),
                tx.getDescription(),
                tx.getMerchant(),
                tx.getCardLast4(),
                tx.getIdempotencyKey(),
                tx.getCreatedAt()
        );
    }
}
