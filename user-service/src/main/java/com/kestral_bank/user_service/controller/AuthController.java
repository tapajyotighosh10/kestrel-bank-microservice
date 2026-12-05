package com.kestral_bank.user_service.controller;

import com.kestral_bank.user_service.dto.ApiResponse;
import com.kestral_bank.user_service.dto.AuthResponse;
import com.kestral_bank.user_service.dto.LoginRequest;
import com.kestral_bank.user_service.dto.OtpDispatchResponse;
import com.kestral_bank.user_service.dto.OtpSendRequest;
import com.kestral_bank.user_service.dto.OtpVerifyRequest;
import com.kestral_bank.user_service.dto.RegisterRequest;
import com.kestral_bank.user_service.dto.TwoFactorVerifyRequest;
import com.kestral_bank.user_service.dto.UserProfileResponse;
import com.kestral_bank.user_service.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public authentication endpoints for registration, OTP verification, login, and 2FA verification.
 */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    @PostMapping("/otp/send")
    public ResponseEntity<ApiResponse<OtpDispatchResponse>> sendOtp(
            @Valid @RequestBody OtpSendRequest request
    ) {
        OtpDispatchResponse response = userService.sendOtp(request);
        return ResponseEntity.ok(ApiResponse.ok("OTP dispatched successfully", response));
    }

    @PostMapping("/otp/verify")
    public ResponseEntity<ApiResponse<Void>> verifyOtp(
            @Valid @RequestBody OtpVerifyRequest request
    ) {
        userService.verifyOtp(request);
        return ResponseEntity.ok(ApiResponse.ok("OTP verified successfully", null));
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserProfileResponse>> register(
            @Valid @RequestBody RegisterRequest request
    ) {
        UserProfileResponse profile = userService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("User registered successfully", profile));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request
    ) {
        AuthResponse authResponse = userService.login(request);
        String message = authResponse.requiresTwoFactor()
                ? "2FA verification required"
                : "Login successful";
        return ResponseEntity.ok(ApiResponse.ok(message, authResponse));
    }

    @PostMapping("/login/verify-2fa")
    public ResponseEntity<ApiResponse<AuthResponse>> verifyTwoFactorLogin(
            @Valid @RequestBody TwoFactorVerifyRequest request
    ) {
        AuthResponse authResponse = userService.verifyTwoFactorLogin(request);
        return ResponseEntity.ok(ApiResponse.ok("2FA verification successful", authResponse));
    }
}
