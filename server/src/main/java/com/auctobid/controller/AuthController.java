package com.auctobid.controller;

import com.auctobid.dto.ApiResponse;
import com.auctobid.dto.auth.AuthData;
import com.auctobid.dto.auth.ChangePasswordRequest;
import com.auctobid.dto.auth.LoginRequest;
import com.auctobid.dto.auth.RegisterRequest;
import com.auctobid.dto.auth.UpdateProfileRequest;
import com.auctobid.dto.auth.UserDto;
import com.auctobid.dto.auth.UserResponseData;
import com.auctobid.security.UserPrincipal;
import com.auctobid.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthData>> register(@RequestBody(required = false) RegisterRequest request) {
        AuthData data = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Account created successfully.", data));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthData>> login(@RequestBody(required = false) LoginRequest request) {
        AuthData data = authService.login(request);
        return ResponseEntity.ok(ApiResponse.ok("Logged in successfully.", data));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponseData>> getMe(@AuthenticationPrincipal UserPrincipal principal) {
        UserDto user = authService.getCurrentUser(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok(new UserResponseData(user)));
    }

    @PatchMapping("/me")
    public ResponseEntity<ApiResponse<UserResponseData>> updateProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody(required = false) UpdateProfileRequest request
    ) {
        UserDto user = authService.updateProfile(principal.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Profile updated successfully.", new UserResponseData(user)));
    }

    @PatchMapping("/password")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody(required = false) ChangePasswordRequest request
    ) {
        authService.changePassword(principal.getId(), request);
        return ResponseEntity.ok(ApiResponse.okMessage("Password updated successfully."));
    }
}
