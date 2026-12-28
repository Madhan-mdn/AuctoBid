package com.auctobid.controller;

import com.auctobid.dto.ApiResponse;
import com.auctobid.dto.bid.BidDto;
import com.auctobid.dto.bid.PlaceBidRequest;
import com.auctobid.dto.bid.RecentActivityDto;
import com.auctobid.security.UserPrincipal;
import com.auctobid.service.BidService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/bids")
public class BidController {

    private final BidService bidService;

    public BidController(BidService bidService) {
        this.bidService = bidService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> placeBid(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody(required = false) PlaceBidRequest request
    ) {
        Map<String, Object> data = bidService.placeBid(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Bid placed successfully.", data));
    }

    @GetMapping("/recent")
    public ResponseEntity<ApiResponse<Map<String, List<RecentActivityDto>>>> getRecentActivity(
            @RequestParam(defaultValue = "10") int limit
    ) {
        List<RecentActivityDto> activity = bidService.getRecentActivity(limit);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("activity", activity)));
    }

    @GetMapping("/my")
    public ResponseEntity<ApiResponse<Map<String, List<Map<String, Object>>>>> getMyBids(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        List<Map<String, Object>> bids = bidService.getMyBids(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok(Map.of("bids", bids)));
    }

    @GetMapping("/seller")
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, List<Map<String, Object>>>>> getSellerBids(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        List<Map<String, Object>> bids = bidService.getSellerBids(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok(Map.of("bids", bids)));
    }

    @GetMapping("/auction/{auctionId}")
    public ResponseEntity<ApiResponse<Map<String, List<BidDto>>>> getAuctionBids(
            @PathVariable Long auctionId
    ) {
        List<BidDto> bids = bidService.getAuctionBids(auctionId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("bids", bids)));
    }
}
