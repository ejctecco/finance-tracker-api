package com.ejctecco.finance.auth.dto;

import com.ejctecco.finance.common.validation.MaxUtf8Bytes;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** BCrypt only accepts 72 bytes, so the password limit is on UTF-8 bytes, not characters. */
public record RegisterRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 8) @MaxUtf8Bytes(72) String password) {

    /** Trims the email before validation so surrounding whitespace is tolerated. */
    public RegisterRequest {
        email = email == null ? null : email.trim();
    }
}
