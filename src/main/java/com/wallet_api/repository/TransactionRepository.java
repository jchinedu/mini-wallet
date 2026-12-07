package com.wallet_api.repository;

import com.wallet_api.entity.Transaction;
import com.wallet_api.entity.TransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    Page<Transaction> findByWalletIdOrderByCreatedAtDescIdDesc(UUID walletId, Pageable pageable);

    List<Transaction> findByWalletIdOrderByCreatedAtAscIdAsc(UUID walletId);

    @Query("""
            SELECT COALESCE(SUM(t.amountKobo), 0)
            FROM Transaction t
            WHERE t.walletId = :walletId
              AND t.type = :type
              AND t.createdAt >= :start
              AND t.createdAt < :end
            """)
    long sumAmountKoboByWalletIdAndTypeBetween(
            @Param("walletId") UUID walletId,
            @Param("type") TransactionType type,
            @Param("start") Instant start,
            @Param("end") Instant end
    );
}
