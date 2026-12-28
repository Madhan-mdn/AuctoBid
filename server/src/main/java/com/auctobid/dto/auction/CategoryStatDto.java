package com.auctobid.dto.auction;

import java.math.BigDecimal;

public record CategoryStatDto(
        String category,
        long totalLots,
        long activeLots,
        long upcomingLots,
        BigDecimal minPrice,
        BigDecimal maxPrice
) {
}
