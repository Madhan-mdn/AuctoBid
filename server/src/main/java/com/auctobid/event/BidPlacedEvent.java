package com.auctobid.event;

import com.auctobid.dto.bid.BidAuctionSummaryDto;
import com.auctobid.dto.bid.BidDto;
import com.auctobid.dto.bid.RecentActivityDto;

public record BidPlacedEvent(
        BidAuctionSummaryDto auction,
        BidDto bid,
        Long outbidUserId,
        Long outbidNotificationId,
        Long sellerUserId,
        Long sellerNotificationId,
        RecentActivityDto globalActivity
) {
}
