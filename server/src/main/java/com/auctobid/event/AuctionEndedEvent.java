package com.auctobid.event;

import com.auctobid.dto.auction.UserSummaryDto;
import java.math.BigDecimal;

public record AuctionEndedEvent(
        Long auctionId,
        String status,
        UserSummaryDto winner,
        BigDecimal finalBid,
        Long winnerUserId,
        Long winnerNotificationId,
        Long sellerUserId,
        Long sellerNotificationId
) {
}
