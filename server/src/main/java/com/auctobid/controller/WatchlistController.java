package com.auctobid.controller;

import com.auctobid.dto.ApiResponse;
import com.auctobid.security.UserPrincipal;
import com.auctobid.service.WatchlistService;
import com.auctobid.service.WatchlistService.AddWatchlistResult;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/watchlists")
public class WatchlistController {

    private final WatchlistService watchlistService;

    public WatchlistController(WatchlistService watchlistService) {
        this.watchlistService = watchlistService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, List<Map<String, Object>>>>> getMyWatchlist(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        List<Map<String, Object>> watchlist = watchlistService.getMyWatchlist(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok(Map.of("watchlist", watchlist)));
    }

    @PostMapping("/{auctionId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addToWatchlist(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long auctionId
    ) {
        AddWatchlistResult result = watchlistService.addToWatchlist(principal.getId(), auctionId);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        String message = result.created() ? "Added to watchlist." : "Already in watchlist.";
        return ResponseEntity.status(status)
                .body(ApiResponse.ok(message, Map.of("entry", result.entry())));
    }

    @DeleteMapping("/{auctionId}")
    public ResponseEntity<ApiResponse<Void>> removeFromWatchlist(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long auctionId
    ) {
        watchlistService.removeFromWatchlist(principal.getId(), auctionId);
        return ResponseEntity.ok(ApiResponse.okMessage("Removed from watchlist."));
    }
}
