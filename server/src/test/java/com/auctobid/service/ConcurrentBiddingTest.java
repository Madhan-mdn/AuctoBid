package com.auctobid.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.auctobid.dto.bid.PlaceBidRequest;
import com.auctobid.entity.Auction;
import com.auctobid.entity.AuctionStatus;
import com.auctobid.entity.User;
import com.auctobid.entity.UserRole;
import com.auctobid.exception.AppException;
import com.auctobid.repository.AuctionRepository;
import com.auctobid.repository.BidRepository;
import com.auctobid.repository.NotificationRepository;
import com.auctobid.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class ConcurrentBiddingTest {

    @Autowired
    private BidService bidService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private BidRepository bidRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void pessimisticLockAllowsOnlyOneWinnerForSimultaneousEqualBids() throws Exception {
        User seller = createTempUser("seller");
        User buyer1 = createTempUser("buyer1");
        User buyer2 = createTempUser("buyer2");

        Auction auction = new Auction();
        auction.setSeller(seller);
        auction.setTitle("Concurrent Lock Test Chronograph Watch");
        auction.setDescription("Testing MySQL FOR UPDATE pessimistic locking under concurrent bids.");
        auction.setCategory("Watches");
        auction.setItemCondition("Mint");
        auction.setStartingPrice(new BigDecimal("1000.00"));
        auction.setMinBidIncrement(new BigDecimal("100.00"));
        auction.setStartTime(Instant.now().minus(5, ChronoUnit.MINUTES));
        auction.setEndTime(Instant.now().plus(1, ChronoUnit.DAYS));
        auction.setStatus(AuctionStatus.active);
        Auction savedAuction = auctionRepository.save(auction);

        try {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch go = new CountDownLatch(1);
            List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());
            List<Long> successes = Collections.synchronizedList(new ArrayList<>());

            try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
                Future<?> f1 = pool.submit(() -> runBid(buyer1.getId(), savedAuction.getId(), ready, go, successes, errors));
                Future<?> f2 = pool.submit(() -> runBid(buyer2.getId(), savedAuction.getId(), ready, go, successes, errors));
                ready.await();
                go.countDown();
                f1.get();
                f2.get();
            }

            assertThat(successes).hasSize(1);
            assertThat(errors).hasSize(1);
            assertThat(errors.get(0)).isInstanceOf(AppException.class);
            assertThat(((AppException) errors.get(0)).getStatus()).isEqualTo(HttpStatus.CONFLICT);

            Auction reloaded = auctionRepository.findById(savedAuction.getId()).orElseThrow();
            assertThat(reloaded.getBidCount()).isEqualTo(1);
            assertThat(reloaded.getCurrentHighestBid()).isEqualByComparingTo("1000.00");
        } finally {
            jdbcTemplate.update("DELETE FROM notifications WHERE auction_id = ?", savedAuction.getId());
            jdbcTemplate.update("DELETE FROM bids WHERE auction_id = ?", savedAuction.getId());
            jdbcTemplate.update("DELETE FROM auctions WHERE id = ?", savedAuction.getId());
            jdbcTemplate.update("DELETE FROM users WHERE id IN (?, ?, ?)", seller.getId(), buyer1.getId(), buyer2.getId());
        }
    }

    private void runBid(
            Long bidderId,
            Long auctionId,
            CountDownLatch ready,
            CountDownLatch go,
            List<Long> successes,
            List<Throwable> errors
    ) {
        ready.countDown();
        try {
            go.await();
            bidService.placeBid(bidderId, new PlaceBidRequest(auctionId, new BigDecimal("1000.00")));
            successes.add(bidderId);
        } catch (Throwable t) {
            errors.add(t);
        }
    }

    private User createTempUser(String tag) {
        User u = new User();
        u.setFullName("Concurrent " + tag);
        u.setEmail("conc_" + tag + "_" + System.nanoTime() + "@auctobid.test");
        u.setPasswordHash("$2b$10$CwTycUXWue0Thq9StjUM0uJ8.z5x9Q6o5jN3mP4lW7t2N8zK5x6yO");
        u.setRole("seller".equals(tag) ? UserRole.seller : UserRole.buyer);
        u.setIsActive(true);
        return userRepository.save(u);
    }
}
