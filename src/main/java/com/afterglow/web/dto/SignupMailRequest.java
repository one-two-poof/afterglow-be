package com.afterglow.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record SignupMailRequest(@NotBlank @Email String email) {
}
