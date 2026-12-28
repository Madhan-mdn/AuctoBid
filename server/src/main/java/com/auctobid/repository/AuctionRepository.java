package com.auctobid.repository;

import com.auctobid.entity.Auction;
import com.auctobid.entity.AuctionStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuctionRepository extends JpaRepository<Auction, Long>, JpaSpecificationExecutor<Auction> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Auction a WHERE a.id = :id")
    Optional<Auction> findByIdForUpdate(@Param("id") Long id);

    List<Auction> findByStatusAndEndTimeLessThanEqual(AuctionStatus status, Instant now);

    List<Auction> findByStatusAndStartTimeLessThanEqualAndEndTimeGreaterThan(
            AuctionStatus status, Instant now1, Instant now2);

    long countByStatus(AuctionStatus status);

    List<Auction> findBySellerId(Long sellerId);

    List<Auction> findByIdNotAndStatusAndEndTimeAfter(Long id, AuctionStatus status, Instant now);

    @Query("""
            SELECT a.category,
                   COUNT(a),
                   SUM(CASE WHEN a.status = com.auctobid.entity.AuctionStatus.active THEN 1 ELSE 0 END),
                   SUM(CASE WHEN a.status = com.auctobid.entity.AuctionStatus.upcoming THEN 1 ELSE 0 END),
                   MIN(COALESCE(a.currentHighestBid, a.startingPrice)),
                   MAX(COALESCE(a.currentHighestBid, a.startingPrice))
            FROM Auction a
            WHERE a.status <> com.auctobid.entity.AuctionStatus.cancelled
            GROUP BY a.category
            """)
    List<Object[]> fetchCategoryStatsRaw();
}
