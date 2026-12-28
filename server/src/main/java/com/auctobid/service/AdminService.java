package com.auctobid.service;

import com.auctobid.dto.auth.UserDto;
import com.auctobid.entity.Auction;
import com.auctobid.entity.AuctionStatus;
import com.auctobid.entity.Notification;
import com.auctobid.entity.NotificationType;
import com.auctobid.entity.User;
import com.auctobid.event.AuctionEndedEvent;
import com.auctobid.exception.AppException;
import com.auctobid.repository.AuctionRepository;
import com.auctobid.repository.NotificationRepository;
import com.auctobid.repository.UserRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminService {

    private final UserRepository userRepository;
    private final AuctionRepository auctionRepository;
    private final NotificationRepository notificationRepository;
    private final ApplicationEventPublisher eventPublisher;

    public AdminService(
            UserRepository userRepository,
            AuctionRepository auctionRepository,
            NotificationRepository notificationRepository,
            ApplicationEventPublisher eventPublisher
    ) {
        this.userRepository = userRepository;
        this.auctionRepository = auctionRepository;
        this.notificationRepository = notificationRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public Map<String, Long> getAdminStats() {
        Map<String, Long> stats = new LinkedHashMap<>();
        stats.put("totalUsers", userRepository.count());
        stats.put("totalAuctions", auctionRepository.count());
        stats.put("activeAuctions", auctionRepository.countByStatus(AuctionStatus.active));
        stats.put("completedAuctions", auctionRepository.countByStatus(AuctionStatus.completed));
        return stats;
    }

    @Transactional(readOnly = true)
    public List<UserDto> getAllUsers() {
        return userRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(UserDto::from)
                .toList();
    }

    public record ToggleUserResult(boolean isActive, UserDto user) {}

    @Transactional
    public ToggleUserResult toggleUserStatus(Long adminId, Long targetUserId) {
        if (targetUserId == null || targetUserId <= 0) {
            throw new AppException("Invalid user ID.", HttpStatus.BAD_REQUEST);
        }
        if (targetUserId.equals(adminId)) {
            throw new AppException("Admins cannot suspend their own account.", HttpStatus.BAD_REQUEST);
        }
        User user = userRepository.findById(targetUserId)
                .orElseThrow(() -> new AppException("User not found.", HttpStatus.NOT_FOUND));
        boolean nextStatus = !Boolean.TRUE.equals(user.getIsActive());
        user.setIsActive(nextStatus);
        User saved = userRepository.save(user);
        return new ToggleUserResult(nextStatus, UserDto.from(saved));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAllAuctionsAdmin() {
        return auctionRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream()
                .map(a -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", a.getId());
                    item.put("sellerId", a.getSeller().getId());
                    item.put("winnerId", a.getWinner() != null ? a.getWinner().getId() : null);
                    item.put("title", a.getTitle());
                    item.put("category", a.getCategory());
                    item.put("itemCondition", a.getItemCondition());
                    item.put("startingPrice", a.getStartingPrice());
                    item.put("currentHighestBid", a.getCurrentHighestBid());
                    item.put("bidCount", a.getBidCount());
                    item.put("startTime", a.getStartTime());
                    item.put("endTime", a.getEndTime());
                    item.put("status", a.getStatus());
                    item.put("createdAt", a.getCreatedAt());
                    item.put("seller", Map.of(
                            "id", a.getSeller().getId(),
                            "fullName", a.getSeller().getFullName(),
                            "email", a.getSeller().getEmail()
                    ));
                    if (a.getWinner() != null) {
                        item.put("winner", Map.of(
                                "id", a.getWinner().getId(),
                                "fullName", a.getWinner().getFullName(),
                                "email", a.getWinner().getEmail()
                        ));
                    } else {
                        item.put("winner", null);
                    }
                    return item;
                })
                .toList();
    }

    @Transactional
    public Map<String, Object> removeAuctionAdmin(Long auctionId) {
        if (auctionId == null || auctionId <= 0) {
            throw new AppException("Invalid auction ID.", HttpStatus.BAD_REQUEST);
        }
        Auction auction = auctionRepository.findById(auctionId)
                .orElseThrow(() -> new AppException("Auction not found.", HttpStatus.NOT_FOUND));

        if (auction.getStatus() == AuctionStatus.completed) {
            throw new AppException("Completed auctions cannot be cancelled.", HttpStatus.BAD_REQUEST);
        }
        if (auction.getStatus() == AuctionStatus.cancelled) {
            throw new AppException("This auction is already cancelled.", HttpStatus.BAD_REQUEST);
        }

        AuctionStatus previousStatus = auction.getStatus();
        auction.setStatus(AuctionStatus.cancelled);
        Auction saved = auctionRepository.save(auction);

        Notification sellerNotif = new Notification();
        sellerNotif.setUser(auction.getSeller());
        sellerNotif.setAuction(auction);
        sellerNotif.setType(NotificationType.system);
        sellerNotif.setMessage("Your auction \"" + auction.getTitle() + "\" was cancelled by an administrator.");
        Long notifId = notificationRepository.save(sellerNotif).getId();

        eventPublisher.publishEvent(new AuctionEndedEvent(
                saved.getId(),
                "cancelled",
                null,
                null,
                null,
                null,
                saved.getSeller().getId(),
                notifId
        ));

        Map<String, Object> auctionMap = new LinkedHashMap<>();
        auctionMap.put("id", saved.getId());
        auctionMap.put("title", saved.getTitle());
        auctionMap.put("status", saved.getStatus());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("auction", auctionMap);
        data.put("previousStatus", previousStatus);
        return data;
    }
}
