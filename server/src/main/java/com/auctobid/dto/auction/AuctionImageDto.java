package com.auctobid.dto.auction;

import com.auctobid.entity.AuctionImage;

public record AuctionImageDto(
        Long id,
        String imageUrl,
        Integer displayOrder,
        Boolean isPrimary
) {
    public static AuctionImageDto from(AuctionImage img) {
        return new AuctionImageDto(
                img.getId(),
                img.getImageUrl(),
                img.getDisplayOrder(),
                img.getIsPrimary()
        );
    }
}
