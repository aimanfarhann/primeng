package com.sakai.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sakai.backend.support.AbstractIntegrationTest;
import com.sakai.backend.user.PasswordResetToken;
import com.sakai.backend.user.PasswordResetTokenRepository;
import com.sakai.backend.user.UserRepository;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Phase 2 gate: register, login, hit a protected endpoint, refresh, logout, and
 * admin-route protection. Also covers login rate limiting (5.9) and password
 * reset. Runs against real PostgreSQL (see {@link AbstractIntegrationTest}).
 */
@AutoConfigureMockMvc
class AuthIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private PasswordResetTokenRepository tokenRepository;

    @Autowired
    private UserRepository userRepository;

    private String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@test.dev";
    }

    private String body(Object... kv) throws Exception {
        var map = new java.util.LinkedHashMap<String, Object>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return objectMapper.writeValueAsString(map);
    }

    @Test
    void registerLoginProtectedRefreshLogout() throws Exception {
        String email = uniqueEmail("reg");

        // Register -> 201 with an access token + refresh cookie.
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("name", "New Customer", "email", email, "password", "password123")))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode regBody = objectMapper.readTree(registered.getResponse().getContentAsString());
        String accessToken = regBody.get("token").asText();
        Cookie refreshCookie = registered.getResponse().getCookie("refresh_token");
        assertThat(accessToken).isNotBlank();
        assertThat(refreshCookie).isNotNull();
        assertThat(regBody.path("user").path("role").asText()).isEqualTo("CUSTOMER");

        // Protected endpoint with the access token -> 200.
        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        // Protected endpoint without a token -> 401.
        mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());

        // Refresh using the cookie -> 200 with a fresh token.
        MvcResult refreshed = mockMvc.perform(post("/api/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isOk())
                .andReturn();
        String newAccess = objectMapper.readTree(refreshed.getResponse().getContentAsString()).get("token").asText();
        assertThat(newAccess).isNotBlank();
        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + newAccess))
                .andExpect(status().isOk());

        // Logout clears the refresh cookie.
        MvcResult loggedOut = mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie cleared = loggedOut.getResponse().getCookie("refresh_token");
        assertThat(cleared).isNotNull();
        assertThat(cleared.getMaxAge()).isZero();
    }

    @Test
    void adminRouteBlocksCustomerButAllowsAdmin() throws Exception {
        String customerToken = loginToken("user@sakai.dev", "user123");
        mockMvc.perform(get("/api/admin/customers").header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        String adminToken = loginToken("admin@sakai.dev", "admin123");
        mockMvc.perform(get("/api/admin/customers").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void loginIsRateLimitedAfterFiveFailures() throws Exception {
        String email = uniqueEmail("rl");
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("email", email, "password", "wrong")))
                    .andExpect(status().isUnauthorized());
        }
        // 6th attempt within the window is blocked.
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("email", email, "password", "wrong")))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void passwordResetChangesCredentials() throws Exception {
        String email = uniqueEmail("reset");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("name", "Reset Me", "email", email, "password", "oldpassword")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("email", email)))
                .andExpect(status().isOk());

        UUID userId = userRepository.findByEmail(email).orElseThrow().getId();
        String token = tokenRepository.findAll().stream()
                .filter(t -> t.getUserId().equals(userId))
                .map(PasswordResetToken::getToken)
                .findFirst()
                .orElseThrow();

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("token", token, "newPassword", "newpassword")))
                .andExpect(status().isOk());

        // New password works, old one does not.
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("email", email, "password", "newpassword")))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("email", email, "password", "oldpassword")))
                .andExpect(status().isUnauthorized());
    }

    private String loginToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("email", email, "password", password)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }
}
