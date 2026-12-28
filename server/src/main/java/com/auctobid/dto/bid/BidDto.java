package com.auctobid.dto.bid;

import com.auctobid.dto.auction.UserSummaryDto;
import com.auctobid.entity.Bid;
import java.math.BigDecimal;
import java.time.Instant;

public record BidDto(
        Long id,
        Long auctionId,
        Long bidderId,
        BigDecimal amount,
        Instant createdAt,
        UserSummaryDto bidder
) {
    public static BidDto from(Bid bid) {
        return new BidDto(
                bid.getId(),
                bid.getAuction() != null ? bid.getAuction().getId() : null,
                bid.getBidder() != null ? bid.getBidder().getId() : null,
                bid.getAmount(),
                bid.getCreatedAt(),
                UserSummaryDto.from(bid.getBidder())
        );
    }
}
