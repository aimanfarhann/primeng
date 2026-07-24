package com.sakai.backend.auth;

import com.sakai.backend.auth.dto.AuthResponse;
import com.sakai.backend.auth.dto.ForgotPasswordRequest;
import com.sakai.backend.auth.dto.LoginRequest;
import com.sakai.backend.auth.dto.RegisterRequest;
import com.sakai.backend.auth.dto.ResetPasswordRequest;
import com.sakai.backend.auth.dto.UserDto;
import com.sakai.backend.security.ApplicationUserDetailsService;
import com.sakai.backend.security.JwtService;
import com.sakai.backend.security.JwtService.TokenType;
import com.sakai.backend.user.User;
import com.sakai.backend.user.UserRepository;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authentication endpoints: register, login (rate limited), refresh, logout,
 * current user, and password reset. Access tokens are short-lived (response
 * body); refresh tokens are long-lived httpOnly cookies.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final ApplicationUserDetailsService userDetailsService;
    private final AuthService authService;
    private final LoginAttemptService loginAttemptService;
    private final PasswordResetService passwordResetService;

    @Value("${app.jwt.refresh-cookie-name}")
    private String refreshCookieName;

    public AuthController(
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            UserRepository userRepository,
            ApplicationUserDetailsService userDetailsService,
            AuthService authService,
            LoginAttemptService loginAttemptService,
            PasswordResetService passwordResetService) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.userDetailsService = userDetailsService;
        this.authService = authService;
        this.loginAttemptService = loginAttemptService;
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        User user = authService.register(request);
        UserDetails principal = userDetailsService.loadUserByUsername(user.getEmail());
        return tokenResponse(HttpStatus.CREATED, principal, user);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        String email = request.email().toLowerCase();
        loginAttemptService.assertNotBlocked(email);
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.password()));
        } catch (BadCredentialsException ex) {
            loginAttemptService.recordFailure(email);
            throw ex;
        }
        loginAttemptService.recordSuccess(email);

        UserDetails principal = (UserDetails) authentication.getPrincipal();
        User user = userRepository.findByEmail(email).orElseThrow();
        return tokenResponse(HttpStatus.OK, principal, user);
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(HttpServletRequest request) {
        String refreshToken = readRefreshCookie(request);
        if (refreshToken == null || !jwtService.isRefreshToken(refreshToken)) {
            throw new BadCredentialsException("Missing or invalid refresh token");
        }
        String email = jwtService.extractUsername(refreshToken);
        UserDetails principal = userDetailsService.loadUserByUsername(email);
        if (!jwtService.isTokenValid(refreshToken, principal, TokenType.REFRESH)) {
            throw new BadCredentialsException("Invalid refresh token");
        }
        User user = userRepository.findByEmail(email).orElseThrow();
        return tokenResponse(HttpStatus.OK, principal, user);
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout() {
        SecurityContextHolder.clearContext();
        ResponseCookie cleared = ResponseCookie.from(refreshCookieName, "")
                .httpOnly(true).secure(false).sameSite("Lax").path("/api/auth").maxAge(0).build();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cleared.toString())
                .body(Map.of("message", "Logged out successfully"));
    }

    @GetMapping("/me")
    public ResponseEntity<UserDto> currentUser(Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
        return ResponseEntity.ok(UserDto.from(user));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        passwordResetService.requestReset(request.email());
        return ResponseEntity.ok(Map.of("message", "If the email exists, a reset link has been sent"));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.reset(request.token(), request.newPassword());
        return ResponseEntity.ok(Map.of("message", "Password has been reset"));
    }

    /** Issues an access token (body) and a rotated refresh cookie. */
    private ResponseEntity<AuthResponse> tokenResponse(HttpStatus status, UserDetails principal, User user) {
        String accessToken = jwtService.generateAccessToken(principal);
        String refreshToken = jwtService.generateRefreshToken(principal);
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(refreshToken).toString())
                .body(new AuthResponse(accessToken, "Bearer", jwtService.getAccessExpirationMs(), UserDto.from(user)));
    }

    private ResponseCookie buildRefreshCookie(String value) {
        return ResponseCookie.from(refreshCookieName, value)
                .httpOnly(true)
                .secure(false) // dev over http; set true behind https in production
                .sameSite("Lax")
                .path("/api/auth")
                .maxAge(Duration.ofMillis(jwtService.getRefreshExpirationMs()))
                .build();
    }

    private String readRefreshCookie(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (refreshCookieName.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
