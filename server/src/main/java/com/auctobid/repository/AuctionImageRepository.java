package com.auctobid.repository;

import com.auctobid.entity.AuctionImage;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuctionImageRepository extends JpaRepository<AuctionImage, Long> {

    List<AuctionImage> findByAuctionIdOrderByDisplayOrderAsc(Long auctionId);

    Optional<AuctionImage> findFirstByAuctionIdOrderByIsPrimaryDescDisplayOrderAsc(Long auctionId);
}
