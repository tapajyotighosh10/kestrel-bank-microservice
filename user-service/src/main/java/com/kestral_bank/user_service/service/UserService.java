package com.kestral_bank.user_service.service;

import com.kestral_bank.user_service.dto.AuthResponse;
import com.kestral_bank.user_service.dto.InternalUserResponse;
import com.kestral_bank.user_service.dto.KycStatusResponse;
import com.kestral_bank.user_service.dto.LoginRequest;
import com.kestral_bank.user_service.dto.OtpDispatchResponse;
import com.kestral_bank.user_service.dto.OtpSendRequest;
import com.kestral_bank.user_service.dto.OtpVerifyRequest;
import com.kestral_bank.user_service.dto.RegisterRequest;
import com.kestral_bank.user_service.dto.TwoFactorVerifyRequest;
import com.kestral_bank.user_service.dto.UserProfileResponse;
import com.kestral_bank.user_service.entity.KycStatus;
import com.kestral_bank.user_service.entity.OtpPurpose;
import com.kestral_bank.user_service.entity.User;
import com.kestral_bank.user_service.exception.DuplicateResourceException;
import com.kestral_bank.user_service.exception.InvalidCredentialsException;
import com.kestral_bank.user_service.exception.ResourceNotFoundException;
import com.kestral_bank.user_service.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.UUID;

/**
 * Handles user registration, authentication, OTP verification, 2FA login, KYC uploads, and profile lookup.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private static final int MINIMUM_BANKING_AGE = 18;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final OtpService otpService;

    @Value("${kyc.storage-dir:./uploads/kyc}")
    private String kycStorageDir;

    public OtpDispatchResponse sendOtp(OtpSendRequest request) {
        String trimmedTarget = request.target().trim();
        if (request.purpose() == OtpPurpose.EMAIL_VERIFY
                && userRepository.existsByEmail(trimmedTarget.toLowerCase())) {
            throw new DuplicateResourceException("An account with this email already exists");
        }
        if (request.purpose() == OtpPurpose.PHONE_VERIFY
                && userRepository.existsByPhone(trimmedTarget)) {
            throw new DuplicateResourceException("An account with this phone number already exists");
        }

        String devOtp = otpService.generateOtp(trimmedTarget, request.purpose());
        return new OtpDispatchResponse(
                trimmedTarget,
                request.purpose(),
                otpService.getTtlSeconds(),
                devOtp
        );
    }

    @Transactional
    public void verifyOtp(OtpVerifyRequest request) {
        otpService.verifyOtp(request.target(), request.purpose(), request.otp());

        if (request.purpose() == OtpPurpose.EMAIL_VERIFY) {
            userRepository.findByEmail(request.target().trim().toLowerCase()).ifPresent(user -> {
                user.setEmailVerified(true);
                userRepository.save(user);
            });
        } else if (request.purpose() == OtpPurpose.PHONE_VERIFY) {
            userRepository.findByPhone(request.target().trim()).ifPresent(user -> {
                user.setPhoneVerified(true);
                userRepository.save(user);
            });
        }
    }

    @Transactional
    public UserProfileResponse register(RegisterRequest request) {
        if (Period.between(request.dateOfBirth(), LocalDate.now()).getYears() < MINIMUM_BANKING_AGE) {
            throw new IllegalArgumentException("You must be at least 18 years old to open a Kestrel Bank account");
        }

        String normalizedEmail = request.email().trim().toLowerCase();
        String normalizedPhone = request.phone().trim();
        String normalizedPan = request.panNumber().trim().toUpperCase();

        if (!otpService.isRecentlyVerified(normalizedEmail, OtpPurpose.EMAIL_VERIFY)) {
            throw new IllegalArgumentException("Please verify your email address with OTP before registering");
        }
        if (!otpService.isRecentlyVerified(normalizedPhone, OtpPurpose.PHONE_VERIFY)) {
            throw new IllegalArgumentException("Please verify your 10-digit mobile number with OTP before registering");
        }

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }
        if (userRepository.existsByPhone(normalizedPhone)) {
            throw new DuplicateResourceException("An account with this phone number already exists");
        }
        if (userRepository.existsByPanNumber(normalizedPan)) {
            throw new DuplicateResourceException("An account with this PAN number already exists");
        }

        User user = User.builder()
                .customerId(generateUniqueCustomerId())
                .fullName(request.fullName().trim())
                .email(normalizedEmail)
                .phone(normalizedPhone)
                .dateOfBirth(request.dateOfBirth())
                .panNumber(normalizedPan)
                .addressLine(request.addressLine().trim())
                .city(request.city().trim())
                .state(request.state().trim())
                .pinCode(request.pinCode().trim())
                .occupation(request.occupation())
                .incomeBracket(request.incomeBracket())
                .passwordHash(passwordEncoder.encode(request.password()))
                .kycStatus(KycStatus.PENDING)
                .emailVerified(true)
                .phoneVerified(true)
                .twoFaEnabled(false)
                .termsAcceptedAt(Instant.now())
                .build();

        User saved = userRepository.save(user);
        log.info("Registered new user userId={} customerId={}", saved.getId(), saved.getCustomerId());
        return toProfileResponse(saved);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new InvalidCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Invalid email or password");
        }

        if (user.isTwoFaEnabled()) {
            String devOtp = otpService.generateOtp(normalizedEmail, OtpPurpose.LOGIN_2FA);
            log.info("2FA challenge initiated for userId={}", user.getId());
            return new AuthResponse(true, null, null, devOtp, toProfileResponse(user));
        }

        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = jwtService.generateRefreshToken(user);
        log.info("User authenticated successfully userId={}", user.getId());

        return new AuthResponse(false, accessToken, refreshToken, null, toProfileResponse(user));
    }

    @Transactional(readOnly = true)
    public AuthResponse verifyTwoFactorLogin(TwoFactorVerifyRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        otpService.verifyOtp(normalizedEmail, OtpPurpose.LOGIN_2FA, request.otp());

        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = jwtService.generateRefreshToken(user);
        log.info("2FA verification succeeded for userId={}", user.getId());

        return new AuthResponse(false, accessToken, refreshToken, null, toProfileResponse(user));
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        User user = findUserById(userId);
        return toProfileResponse(user);
    }

    @Transactional
    public KycStatusResponse uploadKyc(UUID userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("KYC document file must not be empty");
        }

        User user = findUserById(userId);
        String originalName = StringUtils.cleanPath(
                file.getOriginalFilename() != null ? file.getOriginalFilename() : "kyc-document"
        );
        String storageKey = "kyc/" + userId + "/" + UUID.randomUUID() + "-" + originalName;

        // Local filesystem storage for dev; swap to AWS S3Client in cloud profile.
        saveLocalKycFile(storageKey, file);

        user.setKycDocS3Key(storageKey);
        user.setKycStatus(KycStatus.VERIFIED);
        User saved = userRepository.save(user);

        log.info("Updated KYC document for userId={} status={}", saved.getId(), saved.getKycStatus());
        return new KycStatusResponse(saved.getId(), saved.getKycStatus(), saved.getKycDocS3Key());
    }

    @Transactional
    public UserProfileResponse updateTwoFactor(UUID userId, boolean enabled) {
        User user = findUserById(userId);
        user.setTwoFaEnabled(enabled);
        User saved = userRepository.save(user);

        log.info("Updated 2FA setting for userId={} enabled={}", saved.getId(), saved.isTwoFaEnabled());
        return toProfileResponse(saved);
    }

    @Transactional(readOnly = true)
    public InternalUserResponse getInternalUser(UUID userId) {
        User user = findUserById(userId);
        return new InternalUserResponse(user.getId(), user.getKycStatus(), user.getEmail());
    }

    private User findUserById(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private String generateUniqueCustomerId() {
        String candidate;
        do {
            int digits = 100000 + SECURE_RANDOM.nextInt(900000);
            candidate = "KSTL-CIF-" + digits;
        } while (userRepository.existsByCustomerId(candidate));
        return candidate;
    }

    private String maskPan(String panNumber) {
        if (panNumber == null || panNumber.length() < 10) {
            return "••••••••••";
        }
        return panNumber.substring(0, 5) + "••••" + panNumber.charAt(9);
    }

    private void saveLocalKycFile(String storageKey, MultipartFile file) {
        try {
            Path targetPath = Paths.get(kycStorageDir).resolve(storageKey).normalize();
            Files.createDirectories(targetPath.getParent());
            Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store KYC document", ex);
        }
    }

    private UserProfileResponse toProfileResponse(User user) {
        return new UserProfileResponse(
                user.getId(),
                user.getCustomerId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getDateOfBirth(),
                maskPan(user.getPanNumber()),
                user.getCity(),
                user.getState(),
                user.getOccupation(),
                user.getIncomeBracket(),
                user.getKycStatus(),
                user.isEmailVerified(),
                user.isPhoneVerified(),
                user.isTwoFaEnabled(),
                user.getCreatedAt()
        );
    }
}
