package com.example.gradeassure;

import com.example.gradeassure.config.JwtUtils;
import com.example.gradeassure.model.User;
import com.example.gradeassure.model.enums.Role;
import com.example.gradeassure.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AccountSecurityTests {
    private static final String EMAIL = "student@gmail.com";
    private static final String AUTH = "/api/v1/auth/";

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtUtils jwt;
    @MockBean JavaMailSender mail;

    @BeforeEach
    void createStudent() {
        users.deleteAll();
        users.save(User.builder().email(EMAIL).role(Role.STUDENT).password(encoder.encode("OldPass1")).build());
    }

    private User student() {
        return users.findByEmail(EMAIL).orElseThrow();
    }

    private String requestCode() throws Exception {
        mvc.perform(get(AUTH + "sendcode").param("email", EMAIL))
                .andExpect(status().isOk()).andExpect(content().string(""));
        return student().getCode();
    }

    private ResultActions reset(String code, String password) throws Exception {
        return mvc.perform(post(AUTH + "reset-password").contentType(MediaType.APPLICATION_JSON).content(
                String.format("{\"email\":\"%s\",\"code\":\"%s\",\"password\":\"%s\"}", EMAIL, code, password)));
    }

    private String bearer(String email) {
        return "Bearer " + jwt.generateToken(email);
    }

    @Test
    void resetWorksOnceWithTheEmailedCode() throws Exception {
        String code = requestCode();
        verify(mail).send(any(SimpleMailMessage.class));
        mvc.perform(get(AUTH + "changepassword").param("email", EMAIL).param("code", code)).andExpect(status().isOk());
        reset(code, "NewPass1").andExpect(status().isOk());
        assertTrue(encoder.matches("NewPass1", student().getPassword()));
        reset(code, "Another1").andExpect(status().isBadRequest());
    }

    @Test
    void resetNeedsAValidCodeAndPassword() throws Exception {
        reset("123456", "NewPass1").andExpect(status().isBadRequest());
        String code = requestCode();
        reset(code, "weak").andExpect(status().isBadRequest());
        User user = student();
        user.setCodeExpiresAt(Instant.now().minusSeconds(1));
        users.save(user);
        reset(code, "NewPass1").andExpect(status().isBadRequest());
        assertTrue(encoder.matches("OldPass1", student().getPassword()));
    }

    @Test
    void codeIsLockedAfterFiveWrongGuesses() throws Exception {
        String code = requestCode();
        for (int i = 0; i < 5; i++) reset("wrong", "NewPass1").andExpect(status().isBadRequest());
        reset(code, "NewPass1").andExpect(status().isBadRequest());
        requestCode(); // too soon: must not send a new code or reset the counter
        verify(mail, times(1)).send(any(SimpleMailMessage.class));
        reset(code, "NewPass1").andExpect(status().isBadRequest());
    }

    @Test
    void unknownEmailLooksTheSame() throws Exception {
        mvc.perform(get(AUTH + "sendcode").param("email", "nobody@gmail.com"))
                .andExpect(status().isOk()).andExpect(content().string(""));
        verifyNoInteractions(mail);
    }

    @Test
    void registerAndLoginWorkEvenWithAStaleToken() throws Exception {
        mvc.perform(post(AUTH + "register").contentType(MediaType.APPLICATION_JSON).content(
                        "{\"fullName\":\"T\",\"email\":\"teacher@gmail.com\",\"password\":\"Teacher1\",\"roleRequest\":\"TEACHER\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        assertNull(users.findByEmail("teacher@gmail.com").orElseThrow().getCode());
        mvc.perform(post(AUTH + "login").header("Authorization", "Bearer broken")
                .param("email", "teacher@gmail.com").param("password", "Teacher1")).andExpect(status().isOk());
    }

    @Test
    void privateDataNeedsALogin() throws Exception {
        for (String url : new String[]{"/api/v1/requestStudent/findAllStudentRequests",
                "/api/v1/reports/download/pdf?testName=x&email=" + EMAIL}) {
            mvc.perform(get(url)).andExpect(status().isUnauthorized());
            mvc.perform(get(url).header("Authorization", "Bearer broken")).andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/v1/requestStudent/findAllStudentRequests").header("Authorization", bearer(EMAIL)))
                .andExpect(status().isOk());
    }

    @Test
    void studentsCannotActAsSomebodyElse() throws Exception {
        mvc.perform(get("/api/v1/reports/download/pdf").param("testName", "x").param("email", "other@gmail.com")
                .header("Authorization", bearer(EMAIL))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/testStudent/find/all/test").param("email", "other@gmail.com")
                .header("Authorization", bearer(EMAIL))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/testStudent/find/all/test").param("email", EMAIL)
                .header("Authorization", bearer(EMAIL))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/requestStudent/requestStudent").param("testName", "x").param("days", "1")
                .param("email", "other@gmail.com").header("Authorization", bearer(EMAIL))).andExpect(status().isForbidden());
    }
}
