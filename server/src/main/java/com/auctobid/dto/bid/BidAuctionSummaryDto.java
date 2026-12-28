package com.auctobid.dto.bid;

import com.auctobid.entity.Auction;
import com.auctobid.entity.AuctionStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record BidAuctionSummaryDto(
        Long id,
        String title,
        String category,
        AuctionStatus status,
        BigDecimal currentHighestBid,
        BigDecimal minBidIncrement,
        Integer bidCount,
        Instant endTime
) {
    public static BidAuctionSummaryDto from(Auction auction) {
        return new BidAuctionSummaryDto(
                auction.getId(),
                auction.getTitle(),
                auction.getCategory(),
                auction.getStatus(),
                auction.getCurrentHighestBid(),
                auction.getMinBidIncrement(),
                auction.getBidCount(),
                auction.getEndTime()
        );
    }
}
