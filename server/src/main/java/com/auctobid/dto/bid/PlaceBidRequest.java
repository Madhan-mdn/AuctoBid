package com.auctobid.dto.bid;

import java.math.BigDecimal;

public record PlaceBidRequest(
        Long auctionId,
        BigDecimal amount
) {
}
