package com.auctobid.repository;

import com.auctobid.entity.Bid;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BidRepository extends JpaRepository<Bid, Long> {

    List<Bid> findByAuctionIdOrderByCreatedAtDesc(Long auctionId);

    @Query("SELECT b FROM Bid b JOIN FETCH b.bidder WHERE b.auction.id = :auctionId ORDER BY b.createdAt DESC")
    List<Bid> findByAuctionIdWithBidderOrderByCreatedAtDesc(@Param("auctionId") Long auctionId);

    Optional<Bid> findFirstByAuctionIdOrderByAmountDescCreatedAtAsc(Long auctionId);

    List<Bid> findByBidderIdOrderByCreatedAtDesc(Long bidderId);

    List<Bid> findByAuctionSellerIdOrderByCreatedAtDesc(Long sellerId, Pageable pageable);

    List<Bid> findByOrderByCreatedAtDesc(Pageable pageable);
}
