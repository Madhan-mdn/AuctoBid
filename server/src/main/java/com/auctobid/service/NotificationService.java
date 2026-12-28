package com.auctobid.service;

import com.auctobid.entity.Auction;
import com.auctobid.entity.AuctionImage;
import com.auctobid.entity.Notification;
import com.auctobid.exception.AppException;
import com.auctobid.repository.AuctionImageRepository;
import com.auctobid.repository.NotificationRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final AuctionImageRepository auctionImageRepository;

    public NotificationService(
            NotificationRepository notificationRepository,
            AuctionImageRepository auctionImageRepository
    ) {
        this.notificationRepository = notificationRepository;
        this.auctionImageRepository = auctionImageRepository;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getMyNotifications(Long userId) {
        List<Map<String, Object>> notifications = notificationRepository
                .findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 50))
                .stream()
                .map(this::toDto)
                .toList();

        long unreadCount = notifications.stream()
                .filter(n -> !Boolean.TRUE.equals(n.get("isRead")))
                .count();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("notifications", notifications);
        data.put("unreadCount", unreadCount);
        return data;
    }

    @Transactional
    public Map<String, Object> markAsRead(Long userId, Long notificationId) {
        if (notificationId == null || notificationId <= 0) {
            throw new AppException("Invalid notification ID.", HttpStatus.BAD_REQUEST);
        }
        Notification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new AppException("Notification not found.", HttpStatus.NOT_FOUND));
        notification.setIsRead(true);
        Notification saved = notificationRepository.save(notification);
        return toDto(saved);
    }

    @Transactional
    public void markAllAsRead(Long userId) {
        notificationRepository.markAllAsReadByUserId(userId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getNotificationDtoById(Long notificationId) {
        return notificationRepository.findById(notificationId)
                .map(this::toDto)
                .orElse(null);
    }

    public Map<String, Object> toDto(Notification n) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", n.getId());
        item.put("userId", n.getUser().getId());
        item.put("auctionId", n.getAuction() != null ? n.getAuction().getId() : null);
        item.put("type", n.getType());
        item.put("message", n.getMessage());
        item.put("isRead", n.getIsRead());
        item.put("createdAt", n.getCreatedAt());

        if (n.getAuction() != null) {
            Auction a = n.getAuction();
            String thumbnailUrl = auctionImageRepository
                    .findFirstByAuctionIdOrderByIsPrimaryDescDisplayOrderAsc(a.getId())
                    .map(AuctionImage::getImageUrl)
                    .orElse(null);
            Map<String, Object> auctionMap = new LinkedHashMap<>();
            auctionMap.put("id", a.getId());
            auctionMap.put("title", a.getTitle());
            auctionMap.put("status", a.getStatus());
            auctionMap.put("thumbnailUrl", thumbnailUrl);
            item.put("auction", auctionMap);
        } else {
            item.put("auction", null);
        }
        return item;
    }
}
