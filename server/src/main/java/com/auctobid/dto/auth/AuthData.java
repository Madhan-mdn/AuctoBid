package com.auctobid.dto.auth;

public record AuthData(
        UserDto user,
        String token
) {
}
