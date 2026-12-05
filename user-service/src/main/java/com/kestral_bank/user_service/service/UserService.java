package com.kestral_bank.user_service.service;

import com.kestral_bank.user_service.dto.AuthResponse;
import com.kestral_bank.user_service.dto.InternalUserResponse;
import com.kestral_bank.user_service.dto.KycStatusResponse;
import com.kestral_bank.user_service.dto.LoginRequest;
import com.kestral_bank.user_service.dto.RegisterRequest;
import com.kestral_bank.user_service.dto.UserProfileResponse;
import com.kestral_bank.user_service.entity.KycStatus;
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
import java.util.UUID;

/**
 * Handles user registration, authentication, profile lookup, KYC uploads, and 2FA settings.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Value("${kyc.storage-dir:./uploads/kyc}")
    private String kycStorageDir;

    @Transactional
    public UserProfileResponse register(RegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }
        if (userRepository.existsByPhone(request.phone().trim())) {
            throw new DuplicateResourceException("An account with this phone number already exists");
        }

        User user = User.builder()
                .fullName(request.fullName().trim())
                .email(normalizedEmail)
                .phone(request.phone().trim())
                .passwordHash(passwordEncoder.encode(request.password()))
                .kycStatus(KycStatus.PENDING)
                .twoFaEnabled(false)
                .build();

        User saved = userRepository.save(user);
        log.info("Registered new user userId={}", saved.getId());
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

        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = jwtService.generateRefreshToken(user);
        log.info("User authenticated successfully userId={}", user.getId());

        return new AuthResponse(accessToken, refreshToken, toProfileResponse(user));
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
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getKycStatus(),
                user.isTwoFaEnabled(),
                user.getCreatedAt()
        );
    }
}
