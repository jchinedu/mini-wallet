package com.wallet_api;

import com.wallet_api.dto.CreateWalletRequest;
import com.wallet_api.dto.DebitWalletRequest;
import com.wallet_api.dto.FundWalletRequest;
import com.wallet_api.dto.PagedResponse;
import com.wallet_api.dto.ReconciliationResponse;
import com.wallet_api.dto.TransactionResponse;
import com.wallet_api.dto.TransferRequest;
import com.wallet_api.dto.WalletResponse;
import com.wallet_api.entity.TransactionType;
import com.wallet_api.exception.BadRequestException;
import com.wallet_api.exception.DailyLimitExceededException;
import com.wallet_api.exception.DuplicateUsernameException;
import com.wallet_api.exception.IdempotencyConflictException;
import com.wallet_api.exception.InsufficientFundsException;
import com.wallet_api.exception.WalletNotFoundException;
import com.wallet_api.service.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class WalletServiceIntegrationTest {

    @Autowired
    private WalletService walletService;

    private WalletResponse createTestWallet(String prefix) {
        String username = prefix + "_" + UUID.randomUUID().toString().substring(0, 8);
        return walletService.createWallet(new CreateWalletRequest(username, "Test User"));
    }

    @Test
    void debitLargerThanBalanceIsRejectedAndBalanceUnchanged() {
        WalletResponse wallet = createTestWallet("overdraw");
        walletService.fundWallet(wallet.id(), "fund-1",
                new FundWalletRequest(new BigDecimal("500.00"), "Initial deposit"));

        assertThrows(InsufficientFundsException.class, () ->
                walletService.debitWallet(wallet.id(), "debit-1",
                        new DebitWalletRequest(new BigDecimal("500.01"), "Amazon", "1234", "Too big")));

        WalletResponse after = walletService.getWalletById(wallet.id());
        assertEquals(0, new BigDecimal("500.00").compareTo(after.balance()));
    }

    @Test
    void replayingFundWithSameIdempotencyKeyCreditsOnce() {
        WalletResponse wallet = createTestWallet("idem");
        FundWalletRequest req = new FundWalletRequest(new BigDecimal("250.75"), "Topup");

        TransactionResponse first = walletService.fundWallet(wallet.id(), "same-key-1", req);
        TransactionResponse replay = walletService.fundWallet(wallet.id(), "same-key-1", req);

        assertEquals(first.id(), replay.id());
        assertEquals(0, new BigDecimal("250.75").compareTo(replay.balanceAfter()));
        assertEquals(0, new BigDecimal("250.75").compareTo(
                walletService.getWalletById(wallet.id()).balance()));
    }

    @Test
    void reusingIdempotencyKeyWithDifferentBodyIsRejected() {
        WalletResponse wallet = createTestWallet("idem_diff");
        walletService.fundWallet(wallet.id(), "reuse-key",
                new FundWalletRequest(new BigDecimal("100.00"), "First"));

        assertThrows(IdempotencyConflictException.class, () ->
                walletService.fundWallet(wallet.id(), "reuse-key",
                        new FundWalletRequest(new BigDecimal("200.00"), "Different")));
    }

    @Test
    void twoConcurrentDebitsCannotOverdrawWallet() throws Exception {
        WalletResponse wallet = createTestWallet("conc");
        walletService.fundWallet(wallet.id(), "fund-conc",
                new FundWalletRequest(new BigDecimal("1000.00"), "Seed"));

        int threads = 2;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger(0);
        AtomicInteger insufficientCount = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(executor.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    walletService.debitWallet(wallet.id(), "conc-debit-" + idx,
                            new DebitWalletRequest(new BigDecimal("700.00"), "Store", "4321", "Race"));
                    successes.incrementAndGet();
                } catch (InsufficientFundsException e) {
                    insufficientCount.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        ready.await();
        start.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        executor.shutdown();

        assertEquals(1, successes.get());
        assertEquals(1, insufficientCount.get());
        assertEquals(0, new BigDecimal("300.00").compareTo(
                walletService.getWalletById(wallet.id()).balance()));
    }

    @Test
    void rejectsMoreThanTwoDecimalPlacesAndPreservesKoboPrecision() {
        WalletResponse wallet = createTestWallet("kobo");

        assertThrows(BadRequestException.class, () ->
                walletService.fundWallet(wallet.id(), "kobo-bad",
                        new FundWalletRequest(new BigDecimal("10.005"), "Three decimals")));

        assertThrows(BadRequestException.class, () ->
                walletService.fundWallet(wallet.id(), "kobo-max",
                        new FundWalletRequest(new BigDecimal("1000000.01"), "Over max")));

        walletService.fundWallet(wallet.id(), "kobo-1",
                new FundWalletRequest(new BigDecimal("10.55"), "Part 1"));
        walletService.fundWallet(wallet.id(), "kobo-2",
                new FundWalletRequest(new BigDecimal("0.45"), "Part 2"));

        assertEquals(0, new BigDecimal("11.00").compareTo(
                walletService.getWalletById(wallet.id()).balance()));
    }

    @Test
    void duplicateUsernameAndUnknownWalletAreHandledProperly() {
        WalletResponse w = createTestWallet("dup");
        assertThrows(DuplicateUsernameException.class, () ->
                walletService.createWallet(new CreateWalletRequest(w.username(), "Other")));

        assertThrows(WalletNotFoundException.class, () ->
                walletService.getWalletById(UUID.randomUUID()));
    }

    @Test
    void transferMovesMoneyAtomicallyAndSupportsReconciliationAndPagination() {
        WalletResponse alice = createTestWallet("alice");
        WalletResponse bob = createTestWallet("bob");

        walletService.fundWallet(alice.id(), "f1",
                new FundWalletRequest(new BigDecimal("500.00"), "Deposit"));
        walletService.transfer(alice.id(), "t1",
                new TransferRequest(bob.id(), new BigDecimal("125.50"), "Rent split"));

        assertEquals(0, new BigDecimal("374.50").compareTo(
                walletService.getWalletById(alice.id()).balance()));
        assertEquals(0, new BigDecimal("125.50").compareTo(
                walletService.getWalletById(bob.id()).balance()));

        assertThrows(BadRequestException.class, () ->
                walletService.transfer(alice.id(), "t-self",
                        new TransferRequest(alice.id(), new BigDecimal("10.00"), "Self")));

        PagedResponse<TransactionResponse> page0 = walletService.getTransactions(alice.id(), 0, 1);
        assertEquals(2, page0.totalElements());
        assertEquals(1, page0.content().size());
        assertEquals(TransactionType.TRANSFER_OUT, page0.content().getFirst().type());
        assertFalse(page0.last());

        ReconciliationResponse recAlice = walletService.reconcileWallet(alice.id());
        assertTrue(recAlice.reconciled());
        assertEquals(0, BigDecimal.ZERO.compareTo(recAlice.discrepancy()));
        assertEquals(2, recAlice.transactionCount());
    }

    @Test
    void dailyDebitLimitOf200kNairaIsEnforced() {
        WalletResponse wallet = createTestWallet("limit");
        walletService.fundWallet(wallet.id(), "seed-limit",
                new FundWalletRequest(new BigDecimal("300000.00"), "Big deposit"));

        walletService.debitWallet(wallet.id(), "d-1",
                new DebitWalletRequest(new BigDecimal("150000.00"), "Flight", "9999", "Trip"));

        assertThrows(DailyLimitExceededException.class, () ->
                walletService.debitWallet(wallet.id(), "d-2",
                        new DebitWalletRequest(new BigDecimal("50000.01"), "Hotel", "9999", "Over limit")));

        walletService.debitWallet(wallet.id(), "d-3",
                new DebitWalletRequest(new BigDecimal("50000.00"), "Hotel", "9999", "At limit"));

        assertEquals(0, new BigDecimal("100000.00").compareTo(
                walletService.getWalletById(wallet.id()).balance()));
    }
}
