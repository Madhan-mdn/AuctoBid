package com.auctobid.dto.auction;

import com.auctobid.entity.Auction;
import com.auctobid.entity.AuctionStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuctionDto(
        Long id,
        Long sellerId,
        Long winnerId,
        String title,
        String description,
        String category,
        String itemCondition,
        BigDecimal startingPrice,
        BigDecimal minBidIncrement,
        BigDecimal currentHighestBid,
        Integer bidCount,
        Instant startTime,
        Instant endTime,
        AuctionStatus status,
        Instant createdAt,
        Instant updatedAt,
        List<AuctionImageDto> images,
        UserSummaryDto seller,
        UserSummaryDto winner,
        List<AuctionBidDto> bids
) {
    public static AuctionDto fromList(
            Auction auction,
            List<AuctionImageDto> images,
            UserSummaryDto seller,
            UserSummaryDto winner
    ) {
        return new AuctionDto(
                auction.getId(),
                seller != null ? seller.id() : null,
                winner != null ? winner.id() : null,
                auction.getTitle(),
                auction.getDescription(),
                auction.getCategory(),
                auction.getItemCondition(),
                auction.getStartingPrice(),
                auction.getMinBidIncrement(),
                auction.getCurrentHighestBid(),
                auction.getBidCount(),
                auction.getStartTime(),
                auction.getEndTime(),
                auction.getStatus(),
                auction.getCreatedAt(),
                auction.getUpdatedAt(),
                images,
                seller,
                winner,
                null
        );
    }

    public static AuctionDto fromDetail(
            Auction auction,
            List<AuctionImageDto> images,
            UserSummaryDto seller,
            UserSummaryDto winner,
            List<AuctionBidDto> bids
    ) {
        return new AuctionDto(
                auction.getId(),
                seller != null ? seller.id() : null,
                winner != null ? winner.id() : null,
                auction.getTitle(),
                auction.getDescription(),
                auction.getCategory(),
                auction.getItemCondition(),
                auction.getStartingPrice(),
                auction.getMinBidIncrement(),
                auction.getCurrentHighestBid(),
                auction.getBidCount(),
                auction.getStartTime(),
                auction.getEndTime(),
                auction.getStatus(),
                auction.getCreatedAt(),
                auction.getUpdatedAt(),
                images,
                seller,
                winner,
                bids
        );
    }
}
