package com.auctobid.dto.auth;

public record LoginRequest(
        String email,
        String password
) {
}
