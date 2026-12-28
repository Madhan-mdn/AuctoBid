package com.auctobid.service;

import com.auctobid.dto.auction.AuctionImageDto;
import com.auctobid.dto.auction.UserSummaryDto;
import com.auctobid.dto.bid.BidAuctionSummaryDto;
import com.auctobid.dto.bid.BidDto;
import com.auctobid.dto.bid.PlaceBidRequest;
import com.auctobid.dto.bid.RecentActivityDto;
import com.auctobid.dto.bid.RecentActivityDto.ActivityAuctionDto;
import com.auctobid.entity.Auction;
import com.auctobid.entity.AuctionImage;
import com.auctobid.entity.AuctionStatus;
import com.auctobid.entity.Bid;
import com.auctobid.entity.Notification;
import com.auctobid.entity.NotificationType;
import com.auctobid.entity.User;
import com.auctobid.event.BidPlacedEvent;
import com.auctobid.exception.AppException;
import com.auctobid.repository.AuctionImageRepository;
import com.auctobid.repository.AuctionRepository;
import com.auctobid.repository.BidRepository;
import com.auctobid.repository.NotificationRepository;
import com.auctobid.repository.UserRepository;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BidService {

    private static final BigDecimal MAX_BID_AMOUNT = new BigDecimal("9999999999");

    private final AuctionRepository auctionRepository;
    private final AuctionImageRepository auctionImageRepository;
    private final BidRepository bidRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final ApplicationEventPublisher eventPublisher;

    public BidService(
            AuctionRepository auctionRepository,
            AuctionImageRepository auctionImageRepository,
            BidRepository bidRepository,
            UserRepository userRepository,
            NotificationRepository notificationRepository,
            ApplicationEventPublisher eventPublisher
    ) {
        this.auctionRepository = auctionRepository;
        this.auctionImageRepository = auctionImageRepository;
        this.bidRepository = bidRepository;
        this.userRepository = userRepository;
        this.notificationRepository = notificationRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public Map<String, Object> placeBid(Long bidderId, PlaceBidRequest request) {
        if (request == null || request.auctionId() == null || request.auctionId() <= 0) {
            throw new AppException("A valid auctionId is required.", HttpStatus.BAD_REQUEST);
        }
        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new AppException("Bid amount must be a positive number.", HttpStatus.BAD_REQUEST);
        }
        if (request.amount().compareTo(MAX_BID_AMOUNT) > 0) {
            throw new AppException("Bid amount exceeds the maximum allowed limit.", HttpStatus.BAD_REQUEST);
        }

        // Pessimistic row-level lock: SELECT ... FROM auctions WHERE id = ? FOR UPDATE
        Auction auction = auctionRepository.findByIdForUpdate(request.auctionId())
                .orElseThrow(() -> new AppException("Auction not found.", HttpStatus.NOT_FOUND));

        Instant now = Instant.now();
        if (auction.getStatus() == AuctionStatus.upcoming
                && !auction.getStartTime().isAfter(now)
                && auction.getEndTime().isAfter(now)) {
            auction.setStatus(AuctionStatus.active);
        }

        if (auction.getStatus() == AuctionStatus.cancelled) {
            throw new AppException("This auction has been cancelled.", HttpStatus.BAD_REQUEST);
        }
        if (auction.getStatus() == AuctionStatus.completed || !auction.getEndTime().isAfter(now)) {
            throw new AppException("This auction has already ended.", HttpStatus.BAD_REQUEST);
        }
        if (auction.getStatus() != AuctionStatus.active) {
            throw new AppException("This auction is not open for bidding yet.", HttpStatus.BAD_REQUEST);
        }

        if (auction.getSeller().getId().equals(bidderId)) {
            throw new AppException("You cannot place a bid on your own auction.", HttpStatus.FORBIDDEN);
        }

        BigDecimal minRequired = auction.getCurrentHighestBid() == null
                ? auction.getStartingPrice()
                : auction.getCurrentHighestBid().add(auction.getMinBidIncrement());

        if (request.amount().compareTo(minRequired) < 0) {
            throw new AppException(
                    "Bid too low. Minimum valid bid is now " + formatINR(minRequired) + ".",
                    HttpStatus.CONFLICT
            );
        }

        Optional<Bid> previousHighestOpt = bidRepository
                .findFirstByAuctionIdOrderByAmountDescCreatedAtAsc(auction.getId());

        User bidder = userRepository.findById(bidderId)
                .orElseThrow(() -> new AppException("Bidder not found.", HttpStatus.NOT_FOUND));

        Bid bid = new Bid();
        bid.setAuction(auction);
        bid.setBidder(bidder);
        bid.setAmount(request.amount());
        Bid savedBid = bidRepository.save(bid);

        auction.setCurrentHighestBid(request.amount());
        auction.setBidCount(auction.getBidCount() + 1);
        auctionRepository.save(auction);

        Long outbidUserId = null;
        Long outbidNotifId = null;
        if (previousHighestOpt.isPresent()) {
            User prevBidder = previousHighestOpt.get().getBidder();
            if (!prevBidder.getId().equals(bidderId)) {
                Notification outbidNotif = new Notification();
                outbidNotif.setUser(prevBidder);
                outbidNotif.setAuction(auction);
                outbidNotif.setType(NotificationType.outbid);
                outbidNotif.setMessage(
                        "You were outbid on \"" + auction.getTitle() + "\". New highest bid: "
                                + formatINR(request.amount()) + "."
                );
                Notification savedOutbid = notificationRepository.save(outbidNotif);
                outbidUserId = prevBidder.getId();
                outbidNotifId = savedOutbid.getId();
            }
        }

        Notification sellerNotif = new Notification();
        sellerNotif.setUser(auction.getSeller());
        sellerNotif.setAuction(auction);
        sellerNotif.setType(NotificationType.new_bid);
        sellerNotif.setMessage(
                "New bid of " + formatINR(request.amount()) + " placed on \""
                        + auction.getTitle() + "\" by " + bidder.getFullName() + "."
        );
        Notification savedSellerNotif = notificationRepository.save(sellerNotif);

        String thumbnailUrl = auctionImageRepository
                .findFirstByAuctionIdOrderByIsPrimaryDescDisplayOrderAsc(auction.getId())
                .map(AuctionImage::getImageUrl)
                .orElse(null);

        BidAuctionSummaryDto auctionSummary = BidAuctionSummaryDto.from(auction);
        BidDto bidDto = BidDto.from(savedBid);
        RecentActivityDto globalActivity = new RecentActivityDto(
                savedBid.getId(),
                savedBid.getAmount(),
                savedBid.getCreatedAt(),
                firstNameOf(bidder.getFullName()),
                new ActivityAuctionDto(
                        auction.getId(),
                        auction.getTitle(),
                        auction.getCategory(),
                        auction.getStatus(),
                        auction.getBidCount(),
                        auction.getEndTime(),
                        thumbnailUrl
                )
        );

        eventPublisher.publishEvent(new BidPlacedEvent(
                auctionSummary,
                bidDto,
                outbidUserId,
                outbidNotifId,
                auction.getSeller().getId(),
                savedSellerNotif.getId(),
                globalActivity
        ));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("auction", auctionSummary);
        data.put("bid", bidDto);
        return data;
    }

    @Transactional(readOnly = true)
    public List<RecentActivityDto> getRecentActivity(int limit) {
        int safeLimit = Math.min(20, Math.max(1, limit));
        return bidRepository.findByOrderByCreatedAtDesc(PageRequest.of(0, safeLimit)).stream()
                .filter(b -> b.getAuction() != null && b.getAuction().getStatus() != AuctionStatus.cancelled)
                .map(b -> {
                    Auction a = b.getAuction();
                    String thumbnailUrl = auctionImageRepository
                            .findFirstByAuctionIdOrderByIsPrimaryDescDisplayOrderAsc(a.getId())
                            .map(AuctionImage::getImageUrl)
                            .orElse(null);
                    String fullName = b.getBidder() != null ? b.getBidder().getFullName() : "A bidder";
                    return new RecentActivityDto(
                            b.getId(),
                            b.getAmount(),
                            b.getCreatedAt(),
                            firstNameOf(fullName),
                            new ActivityAuctionDto(
                                    a.getId(),
                                    a.getTitle(),
                                    a.getCategory(),
                                    a.getStatus(),
                                    a.getBidCount(),
                                    a.getEndTime(),
                                    thumbnailUrl
                            )
                    );
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BidDto> getAuctionBids(Long auctionId) {
        if (auctionId == null || auctionId <= 0) {
            throw new AppException("Invalid auctionId.", HttpStatus.BAD_REQUEST);
        }
        return bidRepository.findByAuctionIdWithBidderOrderByCreatedAtDesc(auctionId).stream()
                .map(BidDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMyBids(Long bidderId) {
        return bidRepository.findByBidderIdOrderByCreatedAtDesc(bidderId).stream()
                .map(bid -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", bid.getId());
                    item.put("auctionId", bid.getAuction().getId());
                    item.put("bidderId", bidderId);
                    item.put("amount", bid.getAmount());
                    item.put("createdAt", bid.getCreatedAt());

                    Auction a = bid.getAuction();
                    List<AuctionImageDto> images = auctionImageRepository
                            .findByAuctionIdOrderByDisplayOrderAsc(a.getId())
                            .stream()
                            .map(AuctionImageDto::from)
                            .toList();
                    Map<String, Object> auctionMap = new LinkedHashMap<>();
                    auctionMap.put("id", a.getId());
                    auctionMap.put("title", a.getTitle());
                    auctionMap.put("category", a.getCategory());
                    auctionMap.put("status", a.getStatus());
                    auctionMap.put("startingPrice", a.getStartingPrice());
                    auctionMap.put("currentHighestBid", a.getCurrentHighestBid());
                    auctionMap.put("minBidIncrement", a.getMinBidIncrement());
                    auctionMap.put("bidCount", a.getBidCount());
                    auctionMap.put("endTime", a.getEndTime());
                    auctionMap.put("winnerId", a.getWinner() != null ? a.getWinner().getId() : null);
                    auctionMap.put("images", images);
                    item.put("auction", auctionMap);
                    return item;
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getSellerBids(Long sellerId) {
        return bidRepository.findByAuctionSellerIdOrderByCreatedAtDesc(sellerId, PageRequest.of(0, 50)).stream()
                .map(bid -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", bid.getId());
                    item.put("auctionId", bid.getAuction().getId());
                    item.put("bidderId", bid.getBidder().getId());
                    item.put("amount", bid.getAmount());
                    item.put("createdAt", bid.getCreatedAt());

                    Auction a = bid.getAuction();
                    Map<String, Object> auctionMap = new LinkedHashMap<>();
                    auctionMap.put("id", a.getId());
                    auctionMap.put("title", a.getTitle());
                    auctionMap.put("category", a.getCategory());
                    auctionMap.put("status", a.getStatus());
                    auctionMap.put("currentHighestBid", a.getCurrentHighestBid());
                    item.put("auction", auctionMap);
                    item.put("bidder", UserSummaryDto.from(bid.getBidder()));
                    return item;
                })
                .toList();
    }

    private String firstNameOf(String fullName) {
        if (fullName == null || fullName.isBlank()) return "A bidder";
        return fullName.trim().split("\\s+")[0];
    }

    private String formatINR(BigDecimal value) {
        NumberFormat fmt = NumberFormat.getCurrencyInstance(Locale.of("en", "IN"));
        fmt.setMaximumFractionDigits(0);
        return fmt.format(value);
    }
}
