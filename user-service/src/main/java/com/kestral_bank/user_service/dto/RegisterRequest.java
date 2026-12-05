package com.kestral_bank.user_service.dto;

import com.kestral_bank.user_service.entity.IncomeBracket;
import com.kestral_bank.user_service.entity.OccupationType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record RegisterRequest(
        @NotBlank(message = "Full legal name is required")
        @Size(min = 2, max = 100, message = "Full name must be between 2 and 100 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Please enter a valid email address")
        @Pattern(
                regexp = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
                message = "Please enter a valid email address"
        )
        @Size(max = 120, message = "Email must not exceed 120 characters")
        String email,

        @NotBlank(message = "Phone number is required")
        @Pattern(regexp = "^[0-9]{10}$", message = "Phone number must be exactly 10 digits")
        String phone,

        @NotNull(message = "Date of birth is required")
        @Past(message = "Date of birth must be in the past")
        LocalDate dateOfBirth,

        @NotBlank(message = "Password is required")
        @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@$!%*?&#^()_+\\-=]).{8,12}$",
                message = "Password must be 8 to 12 characters with uppercase, lowercase, number, and special character"
        )
        String password,

        @NotBlank(message = "PAN number is required")
        @Pattern(regexp = "^[A-Za-z]{5}[0-9]{4}[A-Za-z]$", message = "PAN must be in format ABCDE1234F")
        String panNumber,

        @NotBlank(message = "Residential address is required")
        @Size(min = 5, max = 255, message = "Address must be between 5 and 255 characters")
        String addressLine,

        @NotBlank(message = "City is required")
        @Size(max = 80, message = "City must not exceed 80 characters")
        String city,

        @NotBlank(message = "State is required")
        @Size(max = 80, message = "State must not exceed 80 characters")
        String state,

        @NotBlank(message = "PIN code is required")
        @Pattern(regexp = "^[1-9][0-9]{5}$", message = "PIN code must be a valid 6-digit Indian PIN")
        String pinCode,

        @NotNull(message = "Occupation is required")
        OccupationType occupation,

        @NotNull(message = "Annual income bracket is required")
        IncomeBracket incomeBracket,

        @AssertTrue(message = "You must accept Kestrel Bank Terms & KYC Policy")
        boolean acceptedTerms
) {
}
