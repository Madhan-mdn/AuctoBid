package com.auctobid.dto.auth;

import com.auctobid.entity.User;
import com.auctobid.entity.UserRole;
import java.time.Instant;

public record UserDto(
        Long id,
        String fullName,
        String email,
        UserRole role,
        String phone,
        Boolean isActive,
        Instant createdAt
) {
    public static UserDto from(User user) {
        return new UserDto(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.getPhone(),
                user.getIsActive(),
                user.getCreatedAt()
        );
    }
}
