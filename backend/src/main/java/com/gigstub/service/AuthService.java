package com.gigstub.service;

import com.gigstub.config.GigStubProperties;
import com.gigstub.domain.entity.User;
import com.gigstub.domain.enums.UserRole;
import com.gigstub.dto.auth.AuthResponse;
import com.gigstub.dto.auth.LoginRequest;
import com.gigstub.dto.auth.RegisterRequest;
import com.gigstub.dto.auth.UserProfileDto;
import com.gigstub.exception.ConflictException;
import com.gigstub.exception.ResourceNotFoundException;
import com.gigstub.exception.UnauthorizedException;
import com.gigstub.repository.UserRepository;
import com.gigstub.security.JwtService;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final GigStubProperties properties;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            GigStubProperties properties) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.properties = properties;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("EMAIL_EXISTS", "An account with this email already exists");
        }

        User user = new User();
        user.setEmail(normalizedEmail);
        user.setFullName(request.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(UserRole.USER);

        User saved = userRepository.save(user);
        return buildAuthResponse(saved);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid email or password");
        }

        return buildAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public UserProfileDto getProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return toProfileDto(user);
    }

    private AuthResponse buildAuthResponse(User user) {
        String token = jwtService.generateToken(user);
        return new AuthResponse(
                token,
                "Bearer",
                properties.getJwt().getExpirationMs(),
                toProfileDto(user));
    }

    private UserProfileDto toProfileDto(User user) {
        return new UserProfileDto(user.getId(), user.getEmail(), user.getFullName(), user.getRole());
    }
}
