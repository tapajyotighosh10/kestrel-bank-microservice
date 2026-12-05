package com.kestral_bank.user_service.service;

import com.kestral_bank.user_service.entity.OtpPurpose;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Generates and verifies 6-digit OTPs for email verification, phone verification, and 2FA login.
 * Uses in-memory TTL storage for local learning; swap to Redis + AWS SNS/SES in production.
 */
@Slf4j
@Service
public class OtpService {

    private static final int OTP_TTL_SECONDS = 300;
    private static final int VERIFIED_TTL_SECONDS = 900;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final Map<String, OtpEntry> pendingOtps = new ConcurrentHashMap<>();
    private final Map<String, Instant> verifiedTargets = new ConcurrentHashMap<>();

    public String generateOtp(String target, OtpPurpose purpose) {
        String normalized = normalize(target, purpose);
        String code = String.valueOf(100000 + SECURE_RANDOM.nextInt(900000));
        pendingOtps.put(key(normalized, purpose), new OtpEntry(code, Instant.now().plusSeconds(OTP_TTL_SECONDS)));

        // Logged only for local dev testing; in production, dispatch via AWS SES / SNS.
        log.info("[DEV OTP] purpose={} target={} code={}", purpose, normalized, code);
        return code;
    }

    public void verifyOtp(String target, OtpPurpose purpose, String otp) {
        String normalized = normalize(target, purpose);
        String cacheKey = key(normalized, purpose);
        OtpEntry entry = pendingOtps.get(cacheKey);

        if (entry == null || Instant.now().isAfter(entry.expiresAt())) {
            pendingOtps.remove(cacheKey);
            throw new IllegalArgumentException("OTP has expired or was not requested");
        }
        if (!entry.code().equals(otp.trim())) {
            throw new IllegalArgumentException("Invalid 6-digit OTP code");
        }

        pendingOtps.remove(cacheKey);
        verifiedTargets.put(cacheKey, Instant.now().plusSeconds(VERIFIED_TTL_SECONDS));
    }

    public boolean isRecentlyVerified(String target, OtpPurpose purpose) {
        String normalized = normalize(target, purpose);
        String cacheKey = key(normalized, purpose);
        Instant validUntil = verifiedTargets.get(cacheKey);
        if (validUntil == null || Instant.now().isAfter(validUntil)) {
            verifiedTargets.remove(cacheKey);
            return false;
        }
        return true;
    }

    public int getTtlSeconds() {
        return OTP_TTL_SECONDS;
    }

    private String normalize(String target, OtpPurpose purpose) {
        String trimmed = target.trim();
        return purpose == OtpPurpose.PHONE_VERIFY ? trimmed : trimmed.toLowerCase();
    }

    private String key(String normalizedTarget, OtpPurpose purpose) {
        return purpose.name() + ":" + normalizedTarget;
    }

    private record OtpEntry(String code, Instant expiresAt) {
    }
}
