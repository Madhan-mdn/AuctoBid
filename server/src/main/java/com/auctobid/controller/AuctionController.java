package com.auctobid.controller;

import com.auctobid.dto.ApiResponse;
import com.auctobid.dto.auction.AuctionDto;
import com.auctobid.dto.auction.CategoryStatDto;
import com.auctobid.dto.auction.UpdateAuctionRequest;
import com.auctobid.security.UserPrincipal;
import com.auctobid.service.AuctionService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/auctions")
public class AuctionController {

    private final AuctionService auctionService;

    public AuctionController(AuctionService auctionService) {
        this.auctionService = auctionService;
    }

    @GetMapping("/categories")
    public ResponseEntity<ApiResponse<Map<String, List<CategoryStatDto>>>> getCategoryStats() {
        List<CategoryStatDto> categories = auctionService.getCategoryStats();
        return ResponseEntity.ok(ApiResponse.ok(Map.of("categories", categories)));
    }

    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> listMyAuctions(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "all") String status,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int limit
    ) {
        Map<String, Object> data = auctionService.listMyAuctions(
                principal.getId(), q, status, sort, page, limit
        );
        return ResponseEntity.ok(ApiResponse.ok(data));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> listAuctions(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "") String category,
            @RequestParam(defaultValue = "") String status,
            @RequestParam(defaultValue = "ending_soon") String sort,
            @RequestParam(defaultValue = "") String sellerId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "12") int limit
    ) {
        Map<String, Object> data = auctionService.listAuctions(
                q, category, status, sort, sellerId, page, limit, principal
        );
        return ResponseEntity.ok(ApiResponse.ok(data));
    }

    @GetMapping("/{id}/related")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getRelatedAuctions(
            @PathVariable Long id,
            @RequestParam(defaultValue = "8") int limit
    ) {
        Map<String, Object> data = auctionService.getRelatedAuctions(id, limit);
        return ResponseEntity.ok(ApiResponse.ok(data));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAuctionById(@PathVariable Long id) {
        Map<String, Object> data = auctionService.getAuctionById(id);
        return ResponseEntity.ok(ApiResponse.ok(data));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, AuctionDto>>> createAuction(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String itemCondition,
            @RequestParam(required = false) String startingPrice,
            @RequestParam(required = false) String minBidIncrement,
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime,
            @RequestPart(value = "images", required = false) List<MultipartFile> images
    ) {
        AuctionDto created = auctionService.createAuction(
                principal.getId(), title, description, category, itemCondition,
                startingPrice, minBidIncrement, startTime, endTime, images
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Auction created successfully.", Map.of("auction", created)));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, AuctionDto>>> updateAuction(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody(required = false) UpdateAuctionRequest request
    ) {
        AuctionDto updated = auctionService.updateAuction(id, principal, request);
        return ResponseEntity.ok(ApiResponse.ok("Auction updated successfully.", Map.of("auction", updated)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, AuctionDto>>> cancelAuction(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        AuctionDto cancelled = auctionService.cancelAuction(id, principal);
        return ResponseEntity.ok(ApiResponse.ok("Auction cancelled successfully.", Map.of("auction", cancelled)));
    }
}
