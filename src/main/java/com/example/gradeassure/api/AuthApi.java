package com.example.gradeassure.api;

import com.example.gradeassure.dto.request.RegisterRequest;
import com.example.gradeassure.dto.request.ResetPasswordRequest;
import com.example.gradeassure.dto.response.JWTResponse;
import com.example.gradeassure.service.UserService;
import com.example.gradeassure.service.auth.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.annotation.security.PermitAll;
import javax.validation.Valid;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("api/v1/auth")
public class AuthApi {

    private final UserService userService;
    private final AuthService authService;

    @PostMapping("/register")
    @PermitAll
    public JWTResponse register(
            @RequestBody @Valid RegisterRequest request) {
        return authService.register(request);
    }
    @PostMapping("/login")
    @PermitAll
    public JWTResponse login(@RequestParam
                             String email,
                             @RequestParam
                             String password) {
        return authService.login(email, password);
    }
    @GetMapping("sendcode")
    public void sendResetCode(@RequestParam String email) {
        userService.sendResetCode(email);
    }

    @GetMapping("changepassword")
    public void checkResetCode(@RequestParam String email, @RequestParam String code) {
        userService.checkResetCode(email, code);
    }

    @PostMapping("reset-password")
    public void resetPassword(@RequestBody @Valid ResetPasswordRequest request) {
        userService.resetPassword(request.getEmail(), request.getCode(), request.getPassword());
    }
}
