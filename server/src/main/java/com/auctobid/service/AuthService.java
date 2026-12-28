package com.auctobid.service;

import com.auctobid.dto.auth.AuthData;
import com.auctobid.dto.auth.ChangePasswordRequest;
import com.auctobid.dto.auth.LoginRequest;
import com.auctobid.dto.auth.RegisterRequest;
import com.auctobid.dto.auth.UpdateProfileRequest;
import com.auctobid.dto.auth.UserDto;
import com.auctobid.entity.User;
import com.auctobid.entity.UserRole;
import com.auctobid.exception.AppException;
import com.auctobid.repository.UserRepository;
import com.auctobid.security.JwtTokenProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Transactional
    public AuthData register(RegisterRequest req) {
        if (req == null || req.fullName() == null || req.fullName().trim().length() < 2) {
            throw new AppException("Full name must be at least 2 characters.", HttpStatus.BAD_REQUEST);
        }
        if (req.email() == null || !req.email().contains("@")) {
            throw new AppException("Please provide a valid email address.", HttpStatus.BAD_REQUEST);
        }
        if (req.password() == null || req.password().length() < 8) {
            throw new AppException("Password must be at least 8 characters.", HttpStatus.BAD_REQUEST);
        }

        String requestedRole = (req.role() == null || req.role().isBlank()) ? "buyer" : req.role().trim().toLowerCase();
        if (!"buyer".equals(requestedRole) && !"seller".equals(requestedRole)) {
            throw new AppException("Role must be either \"buyer\" or \"seller\".", HttpStatus.BAD_REQUEST);
        }

        String normalizedEmail = req.email().trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new AppException("An account with this email already exists.", HttpStatus.CONFLICT);
        }

        User user = new User();
        user.setFullName(req.fullName().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(UserRole.valueOf(requestedRole));
        user.setPhone(req.phone() != null && !req.phone().trim().isEmpty() ? req.phone().trim() : null);
        user.setIsActive(true);

        User saved = userRepository.save(user);
        String token = jwtTokenProvider.generateToken(saved.getId(), saved.getRole());

        return new AuthData(UserDto.from(saved), token);
    }

    @Transactional(readOnly = true)
    public AuthData login(LoginRequest req) {
        if (req == null || req.email() == null || req.email().isBlank()
                || req.password() == null || req.password().isEmpty()) {
            throw new AppException("Email and password are required.", HttpStatus.BAD_REQUEST);
        }

        String normalizedEmail = req.email().trim().toLowerCase();
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new AppException("Invalid email or password.", HttpStatus.UNAUTHORIZED));

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new AppException("Invalid email or password.", HttpStatus.UNAUTHORIZED);
        }

        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new AppException("Your account has been suspended.", HttpStatus.FORBIDDEN);
        }

        String token = jwtTokenProvider.generateToken(user.getId(), user.getRole());
        return new AuthData(UserDto.from(user), token);
    }

    @Transactional(readOnly = true)
    public UserDto getCurrentUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException("User not found.", HttpStatus.NOT_FOUND));
        return UserDto.from(user);
    }

    @Transactional
    public UserDto updateProfile(Long userId, UpdateProfileRequest req) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException("User not found.", HttpStatus.NOT_FOUND));

        if (req != null && req.fullName() != null) {
            String trimmedName = req.fullName().trim();
            if (trimmedName.length() < 2 || trimmedName.length() > 100) {
                throw new AppException("Full name must be between 2 and 100 characters.", HttpStatus.BAD_REQUEST);
            }
            user.setFullName(trimmedName);
        }

        if (req != null && req.phone() != null) {
            String trimmedPhone = req.phone().trim();
            if (trimmedPhone.length() > 20) {
                throw new AppException("Phone number must be 20 characters or fewer.", HttpStatus.BAD_REQUEST);
            }
            user.setPhone(trimmedPhone.isEmpty() ? null : trimmedPhone);
        }

        User saved = userRepository.save(user);
        return UserDto.from(saved);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest req) {
        if (req == null || req.currentPassword() == null || req.currentPassword().isEmpty()
                || req.newPassword() == null || req.newPassword().isEmpty()) {
            throw new AppException("Current password and new password are required.", HttpStatus.BAD_REQUEST);
        }
        if (req.newPassword().length() < 8) {
            throw new AppException("New password must be at least 8 characters.", HttpStatus.BAD_REQUEST);
        }
        if (req.currentPassword().equals(req.newPassword())) {
            throw new AppException("New password must be different from your current password.", HttpStatus.BAD_REQUEST);
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException("User not found.", HttpStatus.NOT_FOUND));

        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw new AppException("Current password is incorrect.", HttpStatus.UNAUTHORIZED);
        }

        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);
    }
}
