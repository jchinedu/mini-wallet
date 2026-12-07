package com.wallet_api.service;

import com.wallet_api.dto.TransactionResponse;
import com.wallet_api.entity.IdempotencyRecord;
import com.wallet_api.entity.Transaction;
import com.wallet_api.exception.BadRequestException;
import com.wallet_api.exception.IdempotencyConflictException;
import com.wallet_api.repository.IdempotencyRecordRepository;
import com.wallet_api.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final TransactionRepository transactionRepository;

    public String requireValidKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BadRequestException("Idempotency-Key header is required");
        }
        String trimmed = idempotencyKey.trim();
        if (trimmed.length() > 128) {
            throw new BadRequestException("Idempotency-Key must not exceed 128 characters");
        }
        return trimmed;
    }

    public String hashRequest(String canonicalPayload) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(canonicalPayload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    public Optional<TransactionResponse> findReplay(
            UUID walletId, String idempotencyKey, String requestHash) {
        Optional<IdempotencyRecord> existing =
                idempotencyRecordRepository.findByWalletIdAndIdempotencyKey(walletId, idempotencyKey);
        if (existing.isEmpty()) {
            return Optional.empty();
        }
        IdempotencyRecord record = existing.get();
        if (!record.getRequestHash().equals(requestHash)) {
            throw new IdempotencyConflictException(
                    "Idempotency-Key was already used with a different request payload");
        }
        Transaction tx = transactionRepository.findById(record.getTransactionId())
                .orElseThrow(() -> new IllegalStateException(
                        "Missing transaction for idempotency record " + record.getId()));
        return Optional.of(WalletMapper.toTransactionResponse(tx));
    }

    public void saveRecord(
            UUID walletId, String idempotencyKey, String requestHash, int status, UUID transactionId) {
        IdempotencyRecord record = IdempotencyRecord.builder()
                .walletId(walletId)
                .idempotencyKey(idempotencyKey)
                .requestHash(requestHash)
                .responseStatus(status)
                .transactionId(transactionId)
                .build();
        idempotencyRecordRepository.save(record);
    }
}
