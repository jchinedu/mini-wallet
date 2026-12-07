package com.wallet_api.controller;

import com.wallet_api.dto.CreateWalletRequest;
import com.wallet_api.dto.DebitWalletRequest;
import com.wallet_api.dto.FundWalletRequest;
import com.wallet_api.dto.PagedResponse;
import com.wallet_api.dto.ReconciliationResponse;
import com.wallet_api.dto.TransactionResponse;
import com.wallet_api.dto.TransferRequest;
import com.wallet_api.dto.WalletResponse;
import com.wallet_api.service.WalletService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/wallets")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService walletService;

    @PostMapping
    public ResponseEntity<WalletResponse> createWallet(@Valid @RequestBody CreateWalletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(walletService.createWallet(request));
    }

    @GetMapping
    public List<WalletResponse> listWallets() {
        return walletService.listWallets();
    }

    @GetMapping("/{id}")
    public WalletResponse getWalletById(@PathVariable UUID id) {
        return walletService.getWalletById(id);
    }

    @GetMapping("/by-username/{username}")
    public WalletResponse getWalletByUsername(@PathVariable String username) {
        return walletService.getWalletByUsername(username);
    }

    @PostMapping("/{id}/fund")
    public TransactionResponse fundWallet(
            @PathVariable UUID id,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody FundWalletRequest request) {
        return walletService.fundWallet(id, idempotencyKey, request);
    }

    @PostMapping("/{id}/debit")
    public TransactionResponse debitWallet(
            @PathVariable UUID id,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody DebitWalletRequest request) {
        return walletService.debitWallet(id, idempotencyKey, request);
    }

    @PostMapping("/{id}/transfer")
    public TransactionResponse transfer(
            @PathVariable UUID id,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        return walletService.transfer(id, idempotencyKey, request);
    }

    @GetMapping("/{id}/transactions")
    public PagedResponse<TransactionResponse> getTransactions(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return walletService.getTransactions(id, page, size);
    }

    @GetMapping("/{id}/reconcile")
    public ReconciliationResponse reconcileWallet(@PathVariable UUID id) {
        return walletService.reconcileWallet(id);
    }
}
