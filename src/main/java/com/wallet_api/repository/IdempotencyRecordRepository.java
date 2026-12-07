package com.wallet_api.repository;

import com.wallet_api.entity.IdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, UUID> {

    Optional<IdempotencyRecord> findByWalletIdAndIdempotencyKey(UUID walletId, String idempotencyKey);
}
