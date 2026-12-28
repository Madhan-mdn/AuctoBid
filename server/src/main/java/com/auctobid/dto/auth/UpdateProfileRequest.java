package com.auctobid.dto.auth;

public record UpdateProfileRequest(
        String fullName,
        String phone
) {
}
