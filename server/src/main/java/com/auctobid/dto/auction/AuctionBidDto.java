package com.auctobid.dto.auction;

import com.auctobid.entity.Bid;
import java.math.BigDecimal;
import java.time.Instant;

public record AuctionBidDto(
        Long id,
        BigDecimal amount,
        Long bidderId,
        Instant createdAt,
        UserSummaryDto bidder
) {
    public static AuctionBidDto from(Bid bid) {
        return new AuctionBidDto(
                bid.getId(),
                bid.getAmount(),
                bid.getBidder() != null ? bid.getBidder().getId() : null,
                bid.getCreatedAt(),
                UserSummaryDto.from(bid.getBidder())
        );
    }
}
