package com.auctobid.dto.auction;

public record UpdateAuctionRequest(
        String title,
        String description,
        String category,
        String itemCondition,
        String startingPrice,
        String minBidIncrement,
        String startTime,
        String endTime
) {
}
