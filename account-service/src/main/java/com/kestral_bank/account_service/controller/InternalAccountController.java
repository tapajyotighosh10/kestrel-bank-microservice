package com.kestral_bank.account_service.controller;

import com.kestral_bank.account_service.dto.ApiResponse;
import com.kestral_bank.account_service.dto.BalanceCheckResponse;
import com.kestral_bank.account_service.service.AccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.UUID;

@RestController
@RequestMapping("/internal/accounts")
@RequiredArgsConstructor
public class InternalAccountController {

    private final AccountService accountService;

    @GetMapping("/{id}/balance-check")
    public ResponseEntity<ApiResponse<BalanceCheckResponse>> checkBalance(
            @PathVariable UUID id,
            @RequestParam BigDecimal amount
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok("Balance check completed", accountService.checkBalance(id, amount))
        );
    }
}
