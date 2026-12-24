package com.example.gradeassure.service;

import com.example.gradeassure.model.User;
import com.example.gradeassure.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

@RequiredArgsConstructor
@Service
public class UserService {
    private static final Duration CODE_LIFETIME = Duration.ofMinutes(15);
    private static final Duration RESEND_DELAY = Duration.ofMinutes(1);
    private static final int MAX_ATTEMPTS = 5;

    private final SecureRandom random = new SecureRandom();
    private final JavaMailSender mailSender;
    private final UserRepository userRepository;
    private final PasswordEncoder encoder;

    /**
     * Emails a reset code. The code must never be part of the response, and the response
     * is the same for unknown emails, so it does not reveal who has an account.
     */
    public void sendResetCode(String email) {
        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) return;
        Instant now = Instant.now();
        if (user.getCodeExpiresAt() != null
                && now.isBefore(user.getCodeExpiresAt().minus(CODE_LIFETIME).plus(RESEND_DELAY))) return;

        String code = String.format("%08d", random.nextInt(100_000_000));
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(email);
        message.setSubject("Сброс пароля");
        message.setText("Код: " + code + "\nОн действует 15 минут. Никому его не показывайте.");
        mailSender.send(message);

        user.setCode(code);
        user.setCodeExpiresAt(now.plus(CODE_LIFETIME));
        user.setCodeAttempts(0);
        userRepository.save(user);
    }

    /** Checks the code without using it up. */
    public void checkResetCode(String email, String code) {
        findByValidCode(email, code);
    }

    public void resetPassword(String email, String code, String newPassword) {
        User user = findByValidCode(email, code);
        user.setPassword(encoder.encode(newPassword));
        user.setCode(null);
        user.setCodeExpiresAt(null);
        user.setCodeAttempts(null);
        userRepository.save(user);
    }

    private User findByValidCode(String email, String code) {
        User user = userRepository.findByEmail(email).orElseThrow(UserService::invalidCode);
        int attempts = user.getCodeAttempts() == null ? 0 : user.getCodeAttempts();
        if (user.getCode() == null || user.getCodeExpiresAt() == null
                || Instant.now().isAfter(user.getCodeExpiresAt()) || attempts >= MAX_ATTEMPTS) {
            throw invalidCode();
        }
        if (!MessageDigest.isEqual(user.getCode().getBytes(StandardCharsets.UTF_8),
                code.getBytes(StandardCharsets.UTF_8))) {
            user.setCodeAttempts(attempts + 1);
            userRepository.save(user);
            throw invalidCode();
        }
        return user;
    }

    private static ResponseStatusException invalidCode() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Неверный или просроченный код");
    }
}
