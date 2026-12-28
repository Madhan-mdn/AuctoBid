package com.auctobid.dto.auction;

import java.math.BigDecimal;

public record SellerStatsDto(
        long totalListings,
        long liveCount,
        long upcomingCount,
        long completedCount,
        long cancelledCount,
        long totalBids,
        BigDecimal completedSales
) {
}
