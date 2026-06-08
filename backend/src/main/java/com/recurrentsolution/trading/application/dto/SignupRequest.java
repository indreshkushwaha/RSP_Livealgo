package com.recurrentsolution.trading.application.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignupRequest(
        @NotBlank @Email
        String email,

        @NotBlank @Size(min = 6, max = 100)
        String password,

        @NotBlank @Size(min = 2, max = 200)
        String displayName
) {}
