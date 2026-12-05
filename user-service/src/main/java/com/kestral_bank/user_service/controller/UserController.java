package com.kestral_bank.user_service.controller;

import com.kestral_bank.user_service.dto.ApiResponse;
import com.kestral_bank.user_service.dto.KycStatusResponse;
import com.kestral_bank.user_service.dto.TwoFactorRequest;
import com.kestral_bank.user_service.dto.UserProfileResponse;
import com.kestral_bank.user_service.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/**
 * Authenticated user profile, KYC, and security endpoints.
 */
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserProfileResponse>> getCurrentUser(
            @AuthenticationPrincipal UUID userId
    ) {
        UserProfileResponse profile = userService.getProfile(userId);
        return ResponseEntity.ok(ApiResponse.ok("User profile fetched", profile));
    }

    @PostMapping(value = "/kyc", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<KycStatusResponse>> uploadKyc(
            @AuthenticationPrincipal UUID userId,
            @RequestPart("file") MultipartFile file
    ) {
        KycStatusResponse response = userService.uploadKyc(userId, file);
        return ResponseEntity.ok(ApiResponse.ok("KYC document uploaded", response));
    }

    @PatchMapping("/security/2fa")
    public ResponseEntity<ApiResponse<UserProfileResponse>> updateTwoFactor(
            @AuthenticationPrincipal UUID userId,
            @Valid @RequestBody TwoFactorRequest request
    ) {
        UserProfileResponse profile = userService.updateTwoFactor(userId, request.enabled());
        return ResponseEntity.ok(ApiResponse.ok("Two-factor authentication updated", profile));
    }
}
