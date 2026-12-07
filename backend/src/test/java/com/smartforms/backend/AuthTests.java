package com.smartforms.backend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartforms.backend.dto.AuthDtos.LoginRequest;
import com.smartforms.backend.dto.AuthDtos.RegisterRequest;
import com.smartforms.backend.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AuthService authService;

    @Test
    void testRegisterNormalizesEmailAndDisplayNameAndRejectsCaseInsensitiveDuplicate() throws Exception {
        RegisterRequest registerReq = new RegisterRequest(
                "Alice.Tester@Example.COM",
                "password123",
                "  Alice Tester  "
        );

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.email").value("alice.tester@example.com"))
                .andExpect(jsonPath("$.displayName").value("Alice Tester"));

        // Attempting to register again with different casing should be rejected with 409 Conflict
        RegisterRequest duplicateReq = new RegisterRequest(
                "alice.tester@example.com",
                "password123",
                "Alice Duplicate"
        );

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateReq)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Email already registered"));
    }

    @Test
    void testRegisterRejectsCaseVariantOfSeededDemoUser() throws Exception {
        RegisterRequest duplicateSeedReq = new RegisterRequest(
                "Demo@SmartForms.DEV",
                "password123",
                "Fake Demo"
        );

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateSeedReq)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Email already registered"));
    }

    @Test
    void testLoginMatchesEmailCaseInsensitivelyAndTrimmed() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("DEMO@SmartForms.Dev", "password123")
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.email").value("demo@smartforms.dev"))
                .andExpect(jsonPath("$.displayName").value("Demo Creator"));

        // Direct service call with surrounding whitespace in email also succeeds
        var serviceRes = authService.login(new LoginRequest("  demo@smartforms.dev  ", "password123"));
        assertNotNull(serviceRes.token());
        assertEquals("demo@smartforms.dev", serviceRes.email());
    }

    @Test
    void testLoginRejectsInvalidPasswordWithUnauthorized() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("demo@smartforms.dev", "wrongpassword")
                        )))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }
}
