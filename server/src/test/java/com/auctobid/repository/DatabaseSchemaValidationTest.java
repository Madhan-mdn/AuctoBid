package com.auctobid.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;

@SpringBootTest
class DatabaseSchemaValidationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private AuctionImageRepository auctionImageRepository;

    @Autowired
    private BidRepository bidRepository;

    @Autowired
    private WatchlistRepository watchlistRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Test
    void allSixRepositoriesExecuteSafeReadOnlyQueries() {
        assertThat(userRepository.count()).isGreaterThanOrEqualTo(0);
        assertThat(auctionRepository.count()).isGreaterThanOrEqualTo(0);
        assertThat(auctionImageRepository.count()).isGreaterThanOrEqualTo(0);
        assertThat(bidRepository.count()).isGreaterThanOrEqualTo(0);
        assertThat(watchlistRepository.count()).isGreaterThanOrEqualTo(0);
        assertThat(notificationRepository.count()).isGreaterThanOrEqualTo(0);

        // Verify safe read-only fetch queries map columns & enums cleanly
        assertThat(userRepository.findAll(PageRequest.of(0, 5))).isNotNull();
        assertThat(auctionRepository.findAll(PageRequest.of(0, 5))).isNotNull();
        assertThat(auctionImageRepository.findAll(PageRequest.of(0, 5))).isNotNull();
        assertThat(bidRepository.findByOrderByCreatedAtDesc(PageRequest.of(0, 5))).isNotNull();
        assertThat(watchlistRepository.findAll(PageRequest.of(0, 5))).isNotNull();
        assertThat(notificationRepository.findAll(PageRequest.of(0, 5))).isNotNull();
    }
}
