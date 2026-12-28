package com.auctobid.dto.auth;

public record ChangePasswordRequest(
        String currentPassword,
        String newPassword
) {
}
