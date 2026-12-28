package com.auctobid.event;

import com.auctobid.dto.auction.AuctionDto;

public record AuctionCreatedEvent(
        AuctionDto auction
) {
}
