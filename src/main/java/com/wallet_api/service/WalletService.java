package com.wallet_api.service;

import com.wallet_api.dto.CreateWalletRequest;
import com.wallet_api.dto.DebitWalletRequest;
import com.wallet_api.dto.FundWalletRequest;
import com.wallet_api.dto.PagedResponse;
import com.wallet_api.dto.ReconciliationResponse;
import com.wallet_api.dto.TransactionResponse;
import com.wallet_api.dto.TransferRequest;
import com.wallet_api.dto.WalletResponse;
import com.wallet_api.entity.Transaction;
import com.wallet_api.entity.TransactionType;
import com.wallet_api.entity.Wallet;
import com.wallet_api.exception.BadRequestException;
import com.wallet_api.exception.DailyLimitExceededException;
import com.wallet_api.exception.DuplicateUsernameException;
import com.wallet_api.exception.InsufficientFundsException;
import com.wallet_api.exception.WalletNotFoundException;
import com.wallet_api.repository.TransactionRepository;
import com.wallet_api.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WalletService {

    private static final ZoneId LAGOS_ZONE = ZoneId.of("Africa/Lagos");

    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final IdempotencyService idempotencyService;

    @Transactional
    public WalletResponse createWallet(CreateWalletRequest request) {
        String username = request.username().trim();
        String fullName = request.fullName().trim();

        if (walletRepository.existsByUsername(username)) {
            throw new DuplicateUsernameException("Username '" + username + "' is already taken");
        }

        Wallet wallet = Wallet.builder()
                .username(username)
                .fullName(fullName)
                .balanceKobo(0L)
                .currency("NGN")
                .build();

        try {
            Wallet saved = walletRepository.saveAndFlush(wallet);
            return WalletMapper.toWalletResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateUsernameException("Username '" + username + "' is already taken");
        }
    }

    @Transactional(readOnly = true)
    public List<WalletResponse> listWallets() {
        return walletRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(WalletMapper::toWalletResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public WalletResponse getWalletById(UUID id) {
        return WalletMapper.toWalletResponse(findWalletOrThrow(id));
    }

    @Transactional(readOnly = true)
    public WalletResponse getWalletByUsername(String username) {
        Wallet wallet = walletRepository.findByUsername(username.trim())
                .orElseThrow(() -> new WalletNotFoundException(
                        "Wallet not found for username: " + username));
        return WalletMapper.toWalletResponse(wallet);
    }

    @Transactional
    public TransactionResponse fundWallet(
            UUID walletId, String idempotencyKey, FundWalletRequest request) {
        String key = idempotencyService.requireValidKey(idempotencyKey);
        long amountKobo = MoneyUtils.toKobo(request.amount());
        String description = normalizeOptional(request.description());
        String requestHash = idempotencyService.hashRequest(
                "FUND|" + walletId + "|" + amountKobo + "|" + description);

        Wallet wallet = findWalletForUpdateOrThrow(walletId);

        Optional<TransactionResponse> replay = idempotencyService.findReplay(walletId, key, requestHash);
        if (replay.isPresent()) {
            return replay.get();
        }

        long newBalance = Math.addExact(wallet.getBalanceKobo(), amountKobo);
        wallet.setBalanceKobo(newBalance);
        walletRepository.save(wallet);

        Transaction tx = transactionRepository.save(Transaction.builder()
                .walletId(walletId)
                .type(TransactionType.FUND)
                .amountKobo(amountKobo)
                .balanceAfterKobo(newBalance)
                .description(description)
                .idempotencyKey(key)
                .build());

        idempotencyService.saveRecord(walletId, key, requestHash, 200, tx.getId());
        return WalletMapper.toTransactionResponse(tx);
    }

    @Transactional
    public TransactionResponse debitWallet(
            UUID walletId, String idempotencyKey, DebitWalletRequest request) {
        String key = idempotencyService.requireValidKey(idempotencyKey);
        long amountKobo = MoneyUtils.toKobo(request.amount());
        String merchant = request.merchant().trim();
        String cardLast4 = request.cardLast4().trim();
        String description = normalizeOptional(request.description());
        String requestHash = idempotencyService.hashRequest(
                "DEBIT|" + walletId + "|" + amountKobo + "|" + merchant + "|" + cardLast4 + "|" + description);

        Wallet wallet = findWalletForUpdateOrThrow(walletId);

        Optional<TransactionResponse> replay = idempotencyService.findReplay(walletId, key, requestHash);
        if (replay.isPresent()) {
            return replay.get();
        }

        if (wallet.getBalanceKobo() < amountKobo) {
            throw new InsufficientFundsException("Insufficient funds for debit");
        }

        enforceDailyDebitLimit(walletId, amountKobo);

        long newBalance = wallet.getBalanceKobo() - amountKobo;
        wallet.setBalanceKobo(newBalance);
        walletRepository.save(wallet);

        Transaction tx = transactionRepository.save(Transaction.builder()
                .walletId(walletId)
                .type(TransactionType.DEBIT)
                .amountKobo(amountKobo)
                .balanceAfterKobo(newBalance)
                .description(description)
                .merchant(merchant)
                .cardLast4(cardLast4)
                .idempotencyKey(key)
                .build());

        idempotencyService.saveRecord(walletId, key, requestHash, 200, tx.getId());
        return WalletMapper.toTransactionResponse(tx);
    }

    @Transactional
    public TransactionResponse transfer(
            UUID sourceWalletId, String idempotencyKey, TransferRequest request) {
        String key = idempotencyService.requireValidKey(idempotencyKey);
        long amountKobo = MoneyUtils.toKobo(request.amount());
        UUID targetWalletId = request.targetWalletId();

        if (sourceWalletId.equals(targetWalletId)) {
            throw new BadRequestException("Cannot transfer to the same wallet");
        }

        String description = normalizeOptional(request.description());
        String requestHash = idempotencyService.hashRequest(
                "TRANSFER|" + sourceWalletId + "|" + targetWalletId + "|" + amountKobo + "|" + description);

        UUID firstId = sourceWalletId.compareTo(targetWalletId) < 0 ? sourceWalletId : targetWalletId;
        UUID secondId = firstId.equals(sourceWalletId) ? targetWalletId : sourceWalletId;

        Wallet firstLocked = findWalletForUpdateOrThrow(firstId);
        Wallet secondLocked = findWalletForUpdateOrThrow(secondId);

        Wallet sourceWallet = firstLocked.getId().equals(sourceWalletId) ? firstLocked : secondLocked;
        Wallet targetWallet = firstLocked.getId().equals(targetWalletId) ? firstLocked : secondLocked;

        Optional<TransactionResponse> replay =
                idempotencyService.findReplay(sourceWalletId, key, requestHash);
        if (replay.isPresent()) {
            return replay.get();
        }

        if (sourceWallet.getBalanceKobo() < amountKobo) {
            throw new InsufficientFundsException("Insufficient funds for transfer");
        }

        long newSourceBalance = sourceWallet.getBalanceKobo() - amountKobo;
        long newTargetBalance = Math.addExact(targetWallet.getBalanceKobo(), amountKobo);

        sourceWallet.setBalanceKobo(newSourceBalance);
        targetWallet.setBalanceKobo(newTargetBalance);
        walletRepository.save(sourceWallet);
        walletRepository.save(targetWallet);

        Transaction outTx = transactionRepository.save(Transaction.builder()
                .walletId(sourceWalletId)
                .type(TransactionType.TRANSFER_OUT)
                .amountKobo(amountKobo)
                .balanceAfterKobo(newSourceBalance)
                .description(description != null ? description : "Transfer to " + targetWallet.getUsername())
                .idempotencyKey(key)
                .build());

        transactionRepository.save(Transaction.builder()
                .walletId(targetWalletId)
                .type(TransactionType.TRANSFER_IN)
                .amountKobo(amountKobo)
                .balanceAfterKobo(newTargetBalance)
                .description(description != null ? description : "Transfer from " + sourceWallet.getUsername())
                .idempotencyKey(key)
                .build());

        idempotencyService.saveRecord(sourceWalletId, key, requestHash, 200, outTx.getId());
        return WalletMapper.toTransactionResponse(outTx);
    }

    @Transactional(readOnly = true)
    public PagedResponse<TransactionResponse> getTransactions(UUID walletId, int page, int size) {
        if (page < 0) {
            throw new BadRequestException("page must be >= 0");
        }
        if (size < 1 || size > 100) {
            throw new BadRequestException("size must be between 1 and 100");
        }
        findWalletOrThrow(walletId);

        Page<TransactionResponse> txPage = transactionRepository
                .findByWalletIdOrderByCreatedAtDescIdDesc(walletId, PageRequest.of(page, size))
                .map(WalletMapper::toTransactionResponse);

        return new PagedResponse<>(
                txPage.getContent(),
                txPage.getNumber(),
                txPage.getSize(),
                txPage.getTotalElements(),
                txPage.getTotalPages(),
                txPage.isLast()
        );
    }

    @Transactional(readOnly = true)
    public ReconciliationResponse reconcileWallet(UUID walletId) {
        Wallet wallet = findWalletOrThrow(walletId);
        List<Transaction> transactions =
                transactionRepository.findByWalletIdOrderByCreatedAtAscIdAsc(walletId);

        long computedKobo = 0L;
        for (Transaction tx : transactions) {
            switch (tx.getType()) {
                case FUND, TRANSFER_IN -> computedKobo = Math.addExact(computedKobo, tx.getAmountKobo());
                case DEBIT, TRANSFER_OUT -> computedKobo -= tx.getAmountKobo();
            }
        }

        long storedKobo = wallet.getBalanceKobo();
        long discrepancyKobo = storedKobo - computedKobo;

        return new ReconciliationResponse(
                walletId,
                MoneyUtils.toNaira(storedKobo),
                MoneyUtils.toNaira(computedKobo),
                MoneyUtils.toNaira(discrepancyKobo),
                discrepancyKobo == 0L,
                transactions.size()
        );
    }

    private void enforceDailyDebitLimit(UUID walletId, long amountKobo) {
        LocalDate today = LocalDate.now(LAGOS_ZONE);
        Instant startOfDay = today.atStartOfDay(LAGOS_ZONE).toInstant();
        Instant startOfTomorrow = today.plusDays(1).atStartOfDay(LAGOS_ZONE).toInstant();

        long spentTodayKobo = transactionRepository.sumAmountKoboByWalletIdAndTypeBetween(
                walletId, TransactionType.DEBIT, startOfDay, startOfTomorrow);

        if (spentTodayKobo + amountKobo > MoneyUtils.DAILY_DEBIT_LIMIT_KOBO) {
            throw new DailyLimitExceededException(
                    "Daily debit limit of ₦200,000 exceeded for today (Africa/Lagos)");
        }
    }

    private Wallet findWalletOrThrow(UUID walletId) {
        return walletRepository.findById(walletId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found: " + walletId));
    }

    private Wallet findWalletForUpdateOrThrow(UUID walletId) {
        return walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found: " + walletId));
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
