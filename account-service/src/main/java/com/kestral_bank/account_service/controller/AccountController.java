package com.kestral_bank.account_service.controller;

import com.kestral_bank.account_service.dto.AccountResponse;
import com.kestral_bank.account_service.dto.AccountRevealResponse;
import com.kestral_bank.account_service.dto.ApiResponse;
import com.kestral_bank.account_service.dto.CreateAccountRequest;
import com.kestral_bank.account_service.dto.DashboardSummaryResponse;
import com.kestral_bank.account_service.dto.DepositRequest;
import com.kestral_bank.account_service.dto.LedgerEntryResponse;
import com.kestral_bank.account_service.entity.EntryType;
import com.kestral_bank.account_service.service.AccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @PostMapping
    public ResponseEntity<ApiResponse<AccountResponse>> createAccount(
            @AuthenticationPrincipal UUID userId,
            @Valid @RequestBody CreateAccountRequest request
    ) {
        AccountResponse response = accountService.createAccount(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Account created successfully", response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<AccountResponse>>> getUserAccounts(
            @AuthenticationPrincipal UUID userId
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Accounts fetched", accountService.getUserAccounts(userId)));
    }

    @GetMapping("/{id}/reveal")
    public ResponseEntity<ApiResponse<AccountRevealResponse>> revealAccount(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok("Account details revealed", accountService.revealAccount(userId, id))
        );
    }

    @PostMapping("/{id}/deposit")
    public ResponseEntity<ApiResponse<AccountResponse>> deposit(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID id,
            @Valid @RequestBody DepositRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok("Deposit completed successfully", accountService.deposit(userId, id, request))
        );
    }

    @GetMapping("/dashboard/summary")
    public ResponseEntity<ApiResponse<DashboardSummaryResponse>> getDashboardSummary(
            @AuthenticationPrincipal UUID userId
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok("Dashboard summary fetched", accountService.getDashboardSummary(userId))
        );
    }

    @GetMapping("/{id}/ledger")
    public ResponseEntity<ApiResponse<Page<LedgerEntryResponse>>> getAccountLedger(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID id,
            @RequestParam(required = false) EntryType type,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        "Account ledger fetched",
                        accountService.getAccountLedger(userId, id, type, search, page, size)
                )
        );
    }
}
