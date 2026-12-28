package com.auctobid.dto.bid;

import com.auctobid.entity.AuctionStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record RecentActivityDto(
        Long id,
        BigDecimal amount,
        Instant createdAt,
        String bidderFirstName,
        ActivityAuctionDto auction
) {
    public record ActivityAuctionDto(
            Long id,
            String title,
            String category,
            AuctionStatus status,
            Integer bidCount,
            Instant endTime,
            String thumbnailUrl
    ) {}
}
