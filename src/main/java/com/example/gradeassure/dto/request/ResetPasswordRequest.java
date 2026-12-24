package com.example.gradeassure.dto.request;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;

@Data
public class ResetPasswordRequest {
    @NotBlank
    private String email;
    @NotBlank
    private String code;
    @NotNull
    @Pattern(regexp = "(?=.*[A-Z])(?=.*\\d).{7,}",
            message = "Пароль должен быть длиннее 6 символов и содержать заглавную букву и цифру")
    private String password;
}
