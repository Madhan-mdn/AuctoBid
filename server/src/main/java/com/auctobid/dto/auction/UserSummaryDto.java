package com.auctobid.dto.auction;

import com.auctobid.entity.User;

public record UserSummaryDto(
        Long id,
        String fullName
) {
    public static UserSummaryDto from(User user) {
        if (user == null) return null;
        return new UserSummaryDto(user.getId(), user.getFullName());
    }
}
