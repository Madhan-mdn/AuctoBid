package com.auctobid.dto.auction;

public record PaginationDto(
        long total,
        int page,
        int limit,
        int totalPages
) {
}
