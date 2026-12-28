package com.auctobid.websocket;

import com.auctobid.event.AuctionCreatedEvent;
import com.auctobid.event.AuctionEndedEvent;
import com.auctobid.event.BidPlacedEvent;
import com.auctobid.service.NotificationService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class StompAuctionEventListener {

    private final SimpMessagingTemplate messagingTemplate;
    private final NotificationService notificationService;

    public StompAuctionEventListener(
            SimpMessagingTemplate messagingTemplate,
            NotificationService notificationService
    ) {
        this.messagingTemplate = messagingTemplate;
        this.notificationService = notificationService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onBidPlaced(BidPlacedEvent event) {
        Map<String, Object> bidUpdate = new LinkedHashMap<>();
        bidUpdate.put("type", "bid:new");
        bidUpdate.put("auction", event.auction());
        bidUpdate.put("bid", event.bid());
        messagingTemplate.convertAndSend("/topic/auctions/" + event.auction().id(), bidUpdate);

        if (event.globalActivity() != null) {
            messagingTemplate.convertAndSend("/topic/activity", event.globalActivity());
        }

        sendNotificationToUser(event.outbidUserId(), event.outbidNotificationId());
        sendNotificationToUser(event.sellerUserId(), event.sellerNotificationId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAuctionEnded(AuctionEndedEvent event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "auction:ended");
        payload.put("auctionId", event.auctionId());
        payload.put("status", event.status());
        payload.put("winner", event.winner());
        payload.put("finalBid", event.finalBid());

        messagingTemplate.convertAndSend("/topic/auctions/" + event.auctionId(), payload);
        messagingTemplate.convertAndSend("/topic/admins", payload);

        sendNotificationToUser(event.winnerUserId(), event.winnerNotificationId());
        sendNotificationToUser(event.sellerUserId(), event.sellerNotificationId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAuctionCreated(AuctionCreatedEvent event) {
        if (event.auction() == null) return;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "auction:created");
        payload.put("auction", event.auction());
        messagingTemplate.convertAndSend("/topic/admins", payload);
    }

    private void sendNotificationToUser(Long userId, Long notificationId) {
        if (userId == null || notificationId == null) return;
        Map<String, Object> dto = notificationService.getNotificationDtoById(notificationId);
        if (dto != null) {
            messagingTemplate.convertAndSendToUser(
                    String.valueOf(userId),
                    "/queue/notifications",
                    dto
            );
        }
    }
}
