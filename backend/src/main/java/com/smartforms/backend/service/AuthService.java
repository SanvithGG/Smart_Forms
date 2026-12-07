package com.smartforms.backend.service;

import com.smartforms.backend.dto.AuthDtos.*;
import com.smartforms.backend.entity.User;
import com.smartforms.backend.exception.ApiException;
import com.smartforms.backend.repository.UserRepository;
import com.smartforms.backend.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /**
     * Registers a new user after normalizing email and display name and verifying
     * no case-insensitive duplicate email already exists.
     */
    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String normalizedEmail = normalizeEmail(req.email());
        String normalizedDisplayName = normalizeDisplayName(req.displayName());
        if (req.password() == null || req.password().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Password is required");
        }

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "Email already registered");
        }

        User user = new User();
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setDisplayName(normalizedDisplayName);
        user = userRepository.save(user);

        String token = jwtService.generateToken(user.getId(), user.getEmail());
        return new AuthResponse(token, user.getId(), user.getEmail(), user.getDisplayName());
    }

    /**
     * Authenticates an existing user using case-insensitive normalized email matching.
     */
    public AuthResponse login(LoginRequest req) {
        String normalizedEmail = normalizeEmail(req.email());
        if (req.password() == null || req.password().isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        String token = jwtService.generateToken(user.getId(), user.getEmail());
        return new AuthResponse(token, user.getId(), user.getEmail(), user.getDisplayName());
    }

    private String normalizeEmail(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Email is required");
        }
        return rawEmail.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeDisplayName(String rawDisplayName) {
        if (rawDisplayName == null || rawDisplayName.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Display name is required");
        }
        return rawDisplayName.trim();
    }
}
