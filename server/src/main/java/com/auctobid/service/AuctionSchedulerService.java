package com.auctobid.service;

import com.auctobid.dto.auction.UserSummaryDto;
import com.auctobid.entity.Auction;
import com.auctobid.entity.AuctionStatus;
import com.auctobid.entity.Bid;
import com.auctobid.entity.Notification;
import com.auctobid.entity.NotificationType;
import com.auctobid.event.AuctionEndedEvent;
import com.auctobid.repository.AuctionRepository;
import com.auctobid.repository.BidRepository;
import com.auctobid.repository.NotificationRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AuctionSchedulerService {

    private static final Logger log = LoggerFactory.getLogger(AuctionSchedulerService.class);

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final NotificationRepository notificationRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;

    public AuctionSchedulerService(
            AuctionRepository auctionRepository,
            BidRepository bidRepository,
            NotificationRepository notificationRepository,
            ApplicationEventPublisher eventPublisher,
            TransactionTemplate transactionTemplate
    ) {
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.notificationRepository = notificationRepository;
        this.eventPublisher = eventPublisher;
        this.transactionTemplate = transactionTemplate;
    }

    @Scheduled(fixedDelay = 15000, initialDelay = 5000)
    public void processAuctionLifecycle() {
        Instant now = Instant.now();

        // 1. Activate upcoming auctions whose start time has arrived
        transactionTemplate.executeWithoutResult(status -> activateUpcomingAuctions(now));

        // 2. Close expired active auctions
        List<Auction> expired = auctionRepository.findByStatusAndEndTimeLessThanEqual(
                AuctionStatus.active, now
        );
        for (Auction candidate : expired) {
            try {
                transactionTemplate.executeWithoutResult(status -> closeExpiredAuction(candidate.getId()));
            } catch (Exception ex) {
                log.error("Failed to close expired auction #{}: {}", candidate.getId(), ex.getMessage());
            }
        }
    }

    protected void activateUpcomingAuctions(Instant now) {
        List<Auction> toActivate = auctionRepository
                .findByStatusAndStartTimeLessThanEqualAndEndTimeGreaterThan(
                        AuctionStatus.upcoming, now, now
                );
        for (Auction auction : toActivate) {
            auction.setStatus(AuctionStatus.active);
        }
        if (!toActivate.isEmpty()) {
            auctionRepository.saveAll(toActivate);
        }
    }

    protected void closeExpiredAuction(Long auctionId) {
        Optional<Auction> lockedOpt = auctionRepository.findByIdForUpdate(auctionId);
        if (lockedOpt.isEmpty()) return;

        Auction auction = lockedOpt.get();
        if (auction.getStatus() != AuctionStatus.active || auction.getEndTime().isAfter(Instant.now())) {
            return;
        }

        Optional<Bid> highestOpt = bidRepository
                .findFirstByAuctionIdOrderByAmountDescCreatedAtAsc(auction.getId());

        auction.setStatus(AuctionStatus.completed);
        auction.setWinner(highestOpt.map(Bid::getBidder).orElse(null));
        auctionRepository.save(auction);

        Long winnerUserId = null;
        Long winnerNotifId = null;
        UserSummaryDto winnerDto = null;

        if (highestOpt.isPresent()) {
            Bid highest = highestOpt.get();
            winnerUserId = highest.getBidder().getId();
            winnerDto = UserSummaryDto.from(highest.getBidder());

            Notification winnerNotif = new Notification();
            winnerNotif.setUser(highest.getBidder());
            winnerNotif.setAuction(auction);
            winnerNotif.setType(NotificationType.auction_won);
            winnerNotif.setMessage("Congratulations! You won \"" + auction.getTitle() + "\".");
            winnerNotifId = notificationRepository.save(winnerNotif).getId();
        }

        Notification sellerNotif = new Notification();
        sellerNotif.setUser(auction.getSeller());
        sellerNotif.setAuction(auction);
        sellerNotif.setType(NotificationType.auction_ended);
        sellerNotif.setMessage(highestOpt.isPresent()
                ? "Your auction \"" + auction.getTitle() + "\" ended! Winner: " + highestOpt.get().getBidder().getFullName() + "."
                : "Your auction \"" + auction.getTitle() + "\" ended with no bids.");
        Long sellerNotifId = notificationRepository.save(sellerNotif).getId();

        eventPublisher.publishEvent(new AuctionEndedEvent(
                auction.getId(),
                "completed",
                winnerDto,
                highestOpt.map(Bid::getAmount).orElse(null),
                winnerUserId,
                winnerNotifId,
                auction.getSeller().getId(),
                sellerNotifId
        ));
    }
}
