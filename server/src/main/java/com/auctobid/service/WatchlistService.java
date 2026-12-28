package com.auctobid.service;

import com.auctobid.dto.auction.AuctionImageDto;
import com.auctobid.entity.Auction;
import com.auctobid.entity.User;
import com.auctobid.entity.Watchlist;
import com.auctobid.exception.AppException;
import com.auctobid.repository.AuctionImageRepository;
import com.auctobid.repository.AuctionRepository;
import com.auctobid.repository.UserRepository;
import com.auctobid.repository.WatchlistRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WatchlistService {

    private final WatchlistRepository watchlistRepository;
    private final AuctionRepository auctionRepository;
    private final AuctionImageRepository auctionImageRepository;
    private final UserRepository userRepository;

    public WatchlistService(
            WatchlistRepository watchlistRepository,
            AuctionRepository auctionRepository,
            AuctionImageRepository auctionImageRepository,
            UserRepository userRepository
    ) {
        this.watchlistRepository = watchlistRepository;
        this.auctionRepository = auctionRepository;
        this.auctionImageRepository = auctionImageRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMyWatchlist(Long userId) {
        return watchlistRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(entry -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", entry.getId());
                    item.put("userId", userId);
                    item.put("auctionId", entry.getAuction().getId());
                    item.put("createdAt", entry.getCreatedAt());

                    Auction a = entry.getAuction();
                    List<AuctionImageDto> images = auctionImageRepository
                            .findByAuctionIdOrderByDisplayOrderAsc(a.getId())
                            .stream()
                            .map(AuctionImageDto::from)
                            .toList();

                    Map<String, Object> auctionMap = new LinkedHashMap<>();
                    auctionMap.put("id", a.getId());
                    auctionMap.put("sellerId", a.getSeller().getId());
                    auctionMap.put("winnerId", a.getWinner() != null ? a.getWinner().getId() : null);
                    auctionMap.put("title", a.getTitle());
                    auctionMap.put("description", a.getDescription());
                    auctionMap.put("category", a.getCategory());
                    auctionMap.put("itemCondition", a.getItemCondition());
                    auctionMap.put("startingPrice", a.getStartingPrice());
                    auctionMap.put("minBidIncrement", a.getMinBidIncrement());
                    auctionMap.put("currentHighestBid", a.getCurrentHighestBid());
                    auctionMap.put("bidCount", a.getBidCount());
                    auctionMap.put("startTime", a.getStartTime());
                    auctionMap.put("endTime", a.getEndTime());
                    auctionMap.put("status", a.getStatus());
                    auctionMap.put("images", images);
                    item.put("auction", auctionMap);
                    return item;
                })
                .toList();
    }

    public record AddWatchlistResult(boolean created, Map<String, Object> entry) {}

    @Transactional
    public AddWatchlistResult addToWatchlist(Long userId, Long auctionId) {
        if (auctionId == null || auctionId <= 0) {
            throw new AppException("Invalid auction ID.", HttpStatus.BAD_REQUEST);
        }
        Auction auction = auctionRepository.findById(auctionId)
                .orElseThrow(() -> new AppException("Auction not found.", HttpStatus.NOT_FOUND));

        Optional<Watchlist> existing = watchlistRepository.findByUserIdAndAuctionId(userId, auctionId);
        boolean created = false;
        Watchlist entry;
        if (existing.isPresent()) {
            entry = existing.get();
        } else {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new AppException("User not found.", HttpStatus.NOT_FOUND));
            Watchlist w = new Watchlist();
            w.setUser(user);
            w.setAuction(auction);
            entry = watchlistRepository.save(w);
            created = true;
        }

        Map<String, Object> entryMap = new LinkedHashMap<>();
        entryMap.put("id", entry.getId());
        entryMap.put("userId", userId);
        entryMap.put("auctionId", auctionId);
        entryMap.put("createdAt", entry.getCreatedAt());
        return new AddWatchlistResult(created, entryMap);
    }

    @Transactional
    public void removeFromWatchlist(Long userId, Long auctionId) {
        if (auctionId == null || auctionId <= 0) {
            throw new AppException("Invalid auction ID.", HttpStatus.BAD_REQUEST);
        }
        watchlistRepository.deleteByUserIdAndAuctionId(userId, auctionId);
    }
}
