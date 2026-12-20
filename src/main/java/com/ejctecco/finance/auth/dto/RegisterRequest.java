package com.ejctecco.finance.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 8, max = 72) String password) {

    /** Trims the email before validation so surrounding whitespace is tolerated. */
    public RegisterRequest {
        email = email == null ? null : email.trim();
    }
}
