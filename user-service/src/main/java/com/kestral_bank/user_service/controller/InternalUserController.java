package com.kestral_bank.user_service.controller;

import com.kestral_bank.user_service.dto.ApiResponse;
import com.kestral_bank.user_service.dto.InternalUserResponse;
import com.kestral_bank.user_service.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Internal endpoints consumed by sibling microservices via OpenFeign.
 */
@RestController
@RequestMapping("/internal/users")
@RequiredArgsConstructor
public class InternalUserController {

    private final UserService userService;

    @GetMapping("/{userId}")
    public ResponseEntity<ApiResponse<InternalUserResponse>> getInternalUser(
            @PathVariable UUID userId
    ) {
        InternalUserResponse response = userService.getInternalUser(userId);
        return ResponseEntity.ok(ApiResponse.ok("Internal user details fetched", response));
    }
}
