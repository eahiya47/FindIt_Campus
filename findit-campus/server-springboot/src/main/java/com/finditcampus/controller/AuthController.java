package com.finditcampus.controller;

import com.finditcampus.dto.ApiDtos;
import com.finditcampus.entity.User;
import com.finditcampus.exception.ApiException;
import com.finditcampus.repository.UserRepository;
import com.finditcampus.security.AuthUser;
import com.finditcampus.security.JwtService;
import com.finditcampus.service.RateLimiterService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final long AUTH_WINDOW_MS = 15L * 60 * 1000;
    private static final int AUTH_MAX_ATTEMPTS = 10;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RateLimiterService rateLimiter;
    private final Set<String> adminEmails;

    public AuthController(
        UserRepository userRepository,
        PasswordEncoder passwordEncoder,
        JwtService jwtService,
        RateLimiterService rateLimiter,
        @Value("${app.admin-emails:}") String adminEmailsRaw
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.rateLimiter = rateLimiter;
        this.adminEmails = Arrays.stream(adminEmailsRaw.split(","))
            .map(String::trim)
            .map(String::toLowerCase)
            .filter(s -> !s.isEmpty())
            .collect(Collectors.toSet());
    }

    public record SignupRequest(String name, String email, String password, String collegeId) {}
    public record LoginRequest(String email, String password) {}

    private boolean isDesignatedAdminEmail(String email) {
        return email != null && adminEmails.contains(email.toLowerCase());
    }

    @PostMapping("/signup")
    public ResponseEntity<Map<String, Object>> signup(@RequestBody SignupRequest req, HttpServletRequest httpReq) {
        rateLimiter.checkLimit(
            "auth:signup",
            httpReq.getRemoteAddr(),
            AUTH_WINDOW_MS,
            AUTH_MAX_ATTEMPTS,
            "Too many attempts. Please wait a few minutes and try again."
        );

        if (req.name() == null || req.name().isBlank()
            || req.email() == null || req.email().isBlank()
            || req.password() == null || req.password().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "name, email and password are required");
        }
        if (req.password().length() < 6) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "password must be at least 6 characters");
        }
        if (userRepository.existsByEmail(req.email())) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with that email already exists");
        }

        User user = new User();
        user.setName(req.name());
        user.setEmail(req.email());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setCollegeId(req.collegeId() != null && !req.collegeId().isBlank() ? req.collegeId() : null);
        user.setAdmin(isDesignatedAdminEmail(req.email()));
        user = userRepository.save(user);

        String token = jwtService.signToken(user.getId(), user.getEmail());
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(Map.of("token", token, "user", ApiDtos.toPublicUser(user)));
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginRequest req, HttpServletRequest httpReq) {
        rateLimiter.checkLimit(
            "auth:login",
            httpReq.getRemoteAddr(),
            AUTH_WINDOW_MS,
            AUTH_MAX_ATTEMPTS,
            "Too many attempts. Please wait a few minutes and try again."
        );

        if (req.email() == null || req.email().isBlank() || req.password() == null || req.password().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "email and password are required");
        }

        User user = userRepository.findByEmail(req.email())
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        if (isDesignatedAdminEmail(user.getEmail()) && !user.isAdmin()) {
            user.setAdmin(true);
            user = userRepository.save(user);
        }

        String token = jwtService.signToken(user.getId(), user.getEmail());
        return Map.of("token", token, "user", ApiDtos.toPublicUser(user));
    }

    @GetMapping("/me")
    public Map<String, Object> me(@AuthenticationPrincipal AuthUser authUser) {
        User user = userRepository.findById(authUser.id())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        return Map.of("user", ApiDtos.toPublicUser(user));
    }
}
