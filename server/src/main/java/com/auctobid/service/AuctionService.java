package com.auctobid.service;

import com.auctobid.dto.auction.AuctionBidDto;
import com.auctobid.dto.auction.AuctionDto;
import com.auctobid.dto.auction.AuctionImageDto;
import com.auctobid.dto.auction.CategoryStatDto;
import com.auctobid.dto.auction.PaginationDto;
import com.auctobid.dto.auction.SellerStatsDto;
import com.auctobid.dto.auction.UpdateAuctionRequest;
import com.auctobid.dto.auction.UserSummaryDto;
import com.auctobid.entity.Auction;
import com.auctobid.entity.AuctionImage;
import com.auctobid.entity.AuctionStatus;
import com.auctobid.entity.User;
import com.auctobid.entity.UserRole;
import com.auctobid.event.AuctionCreatedEvent;
import com.auctobid.event.AuctionEndedEvent;
import com.auctobid.exception.AppException;
import com.auctobid.repository.AuctionImageRepository;
import com.auctobid.repository.AuctionRepository;
import com.auctobid.repository.BidRepository;
import com.auctobid.repository.UserRepository;
import com.auctobid.security.UserPrincipal;
import com.auctobid.service.CloudinaryService.UploadedImage;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AuctionService {

    private static final BigDecimal MIN_STARTING_PRICE = new BigDecimal("500");
    private static final BigDecimal MIN_BID_INCREMENT = new BigDecimal("100");
    private static final int MAX_IMAGES = 5;

    private final AuctionRepository auctionRepository;
    private final AuctionImageRepository auctionImageRepository;
    private final BidRepository bidRepository;
    private final UserRepository userRepository;
    private final CloudinaryService cloudinaryService;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;

    public AuctionService(
            AuctionRepository auctionRepository,
            AuctionImageRepository auctionImageRepository,
            BidRepository bidRepository,
            UserRepository userRepository,
            CloudinaryService cloudinaryService,
            ApplicationEventPublisher eventPublisher,
            TransactionTemplate transactionTemplate
    ) {
        this.auctionRepository = auctionRepository;
        this.auctionImageRepository = auctionImageRepository;
        this.bidRepository = bidRepository;
        this.userRepository = userRepository;
        this.cloudinaryService = cloudinaryService;
        this.eventPublisher = eventPublisher;
        this.transactionTemplate = transactionTemplate;
    }

    @Transactional(readOnly = true)
    public List<CategoryStatDto> getCategoryStats() {
        return auctionRepository.fetchCategoryStatsRaw().stream()
                .map(row -> new CategoryStatDto(
                        String.valueOf(row[0]),
                        ((Number) row[1]).longValue(),
                        row[2] != null ? ((Number) row[2]).longValue() : 0L,
                        row[3] != null ? ((Number) row[3]).longValue() : 0L,
                        row[4] != null ? (BigDecimal) row[4] : BigDecimal.ZERO,
                        row[5] != null ? (BigDecimal) row[5] : BigDecimal.ZERO
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listAuctions(
            String q,
            String category,
            String status,
            String sort,
            String sellerIdRaw,
            int page,
            int limit,
            UserPrincipal currentUser
    ) {
        AuctionStatus normalizedStatus = normalizeStatusFilter(status);

        Long parsedSellerId = null;
        if (sellerIdRaw != null && !sellerIdRaw.isBlank()) {
            try {
                parsedSellerId = Long.parseLong(sellerIdRaw.trim());
                if (parsedSellerId <= 0) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                throw new AppException("Invalid sellerId filter.", HttpStatus.BAD_REQUEST);
            }
        }

        if (normalizedStatus == AuctionStatus.cancelled) {
            if (currentUser == null) {
                throw new AppException("Authentication required to view cancelled auctions.", HttpStatus.UNAUTHORIZED);
            }
            if (currentUser.getRole() != UserRole.admin) {
                if (parsedSellerId != null && !parsedSellerId.equals(currentUser.getId())) {
                    throw new AppException(
                            "You are not authorized to view another seller's cancelled auctions.",
                            HttpStatus.FORBIDDEN
                    );
                }
                parsedSellerId = currentUser.getId();
            }
        }

        int safePage = Math.max(1, page);
        int safeLimit = Math.min(50, Math.max(1, limit));
        Pageable pageable = PageRequest.of(safePage - 1, safeLimit);

        Specification<Auction> spec = buildFilterSpec(
                q, category, normalizedStatus, normalizedStatus == null, parsedSellerId, sort, "ending_soon"
        );

        Page<Auction> resultPage = auctionRepository.findAll(spec, pageable);
        List<AuctionDto> auctions = resultPage.getContent().stream()
                .map(this::toListDto)
                .toList();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("auctions", auctions);
        data.put("serverTime", Instant.now());
        data.put("pagination", new PaginationDto(
                resultPage.getTotalElements(),
                safePage,
                safeLimit,
                resultPage.getTotalPages()
        ));
        return data;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listMyAuctions(
            Long sellerId,
            String q,
            String status,
            String sort,
            int page,
            int limit
    ) {
        AuctionStatus normalizedStatus = normalizeStatusFilter(status);
        int safePage = Math.max(1, page);
        int safeLimit = Math.min(50, Math.max(1, limit));
        Pageable pageable = PageRequest.of(safePage - 1, safeLimit);

        Specification<Auction> spec = buildFilterSpec(
                q, null, normalizedStatus, false, sellerId, sort, "newest"
        );

        Page<Auction> resultPage = auctionRepository.findAll(spec, pageable);
        List<Auction> allSellerRows = auctionRepository.findBySellerId(sellerId);

        long totalListings = allSellerRows.size();
        long liveCount = 0;
        long upcomingCount = 0;
        long completedCount = 0;
        long cancelledCount = 0;
        long totalBids = 0;
        BigDecimal completedSales = BigDecimal.ZERO;

        for (Auction row : allSellerRows) {
            totalBids += row.getBidCount() != null ? row.getBidCount() : 0;
            switch (row.getStatus()) {
                case active -> liveCount++;
                case upcoming -> upcomingCount++;
                case completed -> {
                    completedCount++;
                    if (row.getCurrentHighestBid() != null) {
                        completedSales = completedSales.add(row.getCurrentHighestBid());
                    }
                }
                case cancelled -> cancelledCount++;
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("auctions", resultPage.getContent().stream().map(this::toListDto).toList());
        data.put("stats", new SellerStatsDto(
                totalListings, liveCount, upcomingCount, completedCount, cancelledCount, totalBids, completedSales
        ));
        data.put("serverTime", Instant.now());
        data.put("pagination", new PaginationDto(
                resultPage.getTotalElements(),
                safePage,
                safeLimit,
                resultPage.getTotalPages()
        ));
        return data;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAuctionById(Long id) {
        if (id == null || id <= 0) {
            throw new AppException("Invalid auction ID.", HttpStatus.BAD_REQUEST);
        }
        Auction auction = auctionRepository.findById(id)
                .orElseThrow(() -> new AppException("Auction not found.", HttpStatus.NOT_FOUND));

        List<AuctionImageDto> images = auctionImageRepository.findByAuctionIdOrderByDisplayOrderAsc(id)
                .stream()
                .map(AuctionImageDto::from)
                .toList();
        List<AuctionBidDto> bids = bidRepository.findByAuctionIdWithBidderOrderByCreatedAtDesc(id)
                .stream()
                .map(AuctionBidDto::from)
                .toList();

        AuctionDto dto = AuctionDto.fromDetail(
                auction,
                images,
                UserSummaryDto.from(auction.getSeller()),
                UserSummaryDto.from(auction.getWinner()),
                bids
        );

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("auction", dto);
        data.put("serverTime", Instant.now());
        return data;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getRelatedAuctions(Long id, int limit) {
        if (id == null || id <= 0) {
            throw new AppException("Invalid auction ID.", HttpStatus.BAD_REQUEST);
        }
        int safeLimit = Math.min(12, Math.max(1, limit));
        Auction current = auctionRepository.findById(id)
                .orElseThrow(() -> new AppException("Auction not found.", HttpStatus.NOT_FOUND));

        BigDecimal currentPrice = current.getCurrentHighestBid() != null
                ? current.getCurrentHighestBid()
                : current.getStartingPrice();
        double currentPriceVal = currentPrice.doubleValue();

        List<String> keywords = Arrays.stream(
                        (current.getTitle() == null ? "" : current.getTitle()).toLowerCase().split("[^a-z0-9]+")
                )
                .filter(w -> w.length() >= 4)
                .toList();

        List<Auction> candidates = auctionRepository.findByIdNotAndStatusAndEndTimeAfter(
                id, AuctionStatus.active, Instant.now()
        );

        record ScoredAuction(AuctionDto dto, int score, Instant endTime) {}

        List<ScoredAuction> scored = new ArrayList<>();
        for (Auction candidate : candidates) {
            int score = 0;
            if (candidate.getCategory().equals(current.getCategory())) {
                score += 100;
            }
            String haystack = (candidate.getTitle() + " " + candidate.getDescription()).toLowerCase();
            for (String kw : keywords) {
                if (haystack.contains(kw)) {
                    score += 12;
                }
            }
            BigDecimal candidatePrice = candidate.getCurrentHighestBid() != null
                    ? candidate.getCurrentHighestBid()
                    : candidate.getStartingPrice();
            double priceDiffRatio = currentPriceVal > 0
                    ? Math.abs(candidatePrice.doubleValue() - currentPriceVal) / currentPriceVal
                    : 1.0;
            if (priceDiffRatio <= 0.35) {
                score += 25;
            } else if (priceDiffRatio <= 0.75) {
                score += 12;
            }
            scored.add(new ScoredAuction(toListDto(candidate), score, candidate.getEndTime()));
        }

        scored.sort(Comparator.comparingInt(ScoredAuction::score).reversed()
                .thenComparing(ScoredAuction::endTime));

        List<AuctionDto> related = scored.stream()
                .limit(safeLimit)
                .map(ScoredAuction::dto)
                .toList();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("auctions", related);
        data.put("serverTime", Instant.now());
        return data;
    }

    public AuctionDto createAuction(
            Long sellerId,
            String title,
            String description,
            String category,
            String itemCondition,
            String startingPriceRaw,
            String minBidIncrementRaw,
            String startTimeRaw,
            String endTimeRaw,
            List<MultipartFile> images
    ) {
        String trimmedTitle = title == null ? "" : title.trim();
        if (trimmedTitle.length() < 10 || trimmedTitle.length() > 120) {
            throw new AppException("Title must be between 10 and 120 characters.", HttpStatus.BAD_REQUEST);
        }
        String trimmedDesc = description == null ? "" : description.trim();
        if (trimmedDesc.length() < 20) {
            throw new AppException("Description must be at least 20 characters.", HttpStatus.BAD_REQUEST);
        }
        String trimmedCategory = category == null ? "" : category.trim();
        if (trimmedCategory.isEmpty()) {
            throw new AppException("Category is required.", HttpStatus.BAD_REQUEST);
        }
        String trimmedCondition = itemCondition == null ? "" : itemCondition.trim();
        if (trimmedCondition.isEmpty()) {
            throw new AppException("Item condition is required.", HttpStatus.BAD_REQUEST);
        }

        BigDecimal startingPrice = parseDecimal(startingPriceRaw, MIN_STARTING_PRICE,
                "Starting price must be at least ₹500.");
        BigDecimal minBidIncrement = parseDecimal(minBidIncrementRaw, MIN_BID_INCREMENT,
                "Minimum bid increment must be at least ₹100.");

        Instant startTime = parseInstant(startTimeRaw);
        Instant endTime = parseInstant(endTimeRaw);
        if (!endTime.isAfter(startTime)) {
            throw new AppException("Auction end time must be after start time.", HttpStatus.BAD_REQUEST);
        }
        if (!endTime.isAfter(Instant.now())) {
            throw new AppException("Auction end time must be in the future.", HttpStatus.BAD_REQUEST);
        }

        List<MultipartFile> files = images == null ? List.of() : images.stream()
                .filter(f -> f != null && !f.isEmpty())
                .toList();
        if (files.size() > MAX_IMAGES) {
            throw new AppException("You can upload up to 5 images per auction.", HttpStatus.BAD_REQUEST);
        }

        // Upload to Cloudinary BEFORE opening the DB transaction
        List<UploadedImage> uploadedImages = new ArrayList<>();
        try {
            for (MultipartFile file : files) {
                uploadedImages.add(cloudinaryService.uploadImage(file));
            }
            return transactionTemplate.execute(status -> persistAuctionWithImages(
                    sellerId, trimmedTitle, trimmedDesc, trimmedCategory, trimmedCondition,
                    startingPrice, minBidIncrement, startTime, endTime, uploadedImages
            ));
        } catch (RuntimeException ex) {
            for (UploadedImage img : uploadedImages) {
                cloudinaryService.deleteImage(img.publicId());
            }
            throw ex;
        }
    }

    protected AuctionDto persistAuctionWithImages(
            Long sellerId,
            String title,
            String description,
            String category,
            String itemCondition,
            BigDecimal startingPrice,
            BigDecimal minBidIncrement,
            Instant startTime,
            Instant endTime,
            List<UploadedImage> uploadedImages
    ) {
        User seller = userRepository.findById(sellerId)
                .orElseThrow(() -> new AppException("Seller not found.", HttpStatus.NOT_FOUND));

        Auction auction = new Auction();
        auction.setSeller(seller);
        auction.setTitle(title);
        auction.setDescription(description);
        auction.setCategory(category);
        auction.setItemCondition(itemCondition);
        auction.setStartingPrice(startingPrice);
        auction.setMinBidIncrement(minBidIncrement);
        auction.setStartTime(startTime);
        auction.setEndTime(endTime);
        auction.setStatus(computeInitialStatus(startTime, endTime));

        Auction saved = auctionRepository.save(auction);

        List<AuctionImageDto> imageDtos = new ArrayList<>();
        for (int i = 0; i < uploadedImages.size(); i++) {
            UploadedImage uploaded = uploadedImages.get(i);
            AuctionImage image = new AuctionImage();
            image.setAuction(saved);
            image.setImageUrl(uploaded.imageUrl());
            image.setPublicId(uploaded.publicId());
            image.setDisplayOrder(i);
            image.setIsPrimary(i == 0);
            imageDtos.add(AuctionImageDto.from(auctionImageRepository.save(image)));
        }

        AuctionDto dto = AuctionDto.fromList(saved, imageDtos, UserSummaryDto.from(seller), null);
        eventPublisher.publishEvent(new AuctionCreatedEvent(dto));
        return dto;
    }

    @Transactional
    public AuctionDto updateAuction(Long auctionId, UserPrincipal currentUser, UpdateAuctionRequest req) {
        if (auctionId == null || auctionId <= 0) {
            throw new AppException("Invalid auction ID.", HttpStatus.BAD_REQUEST);
        }
        Auction auction = auctionRepository.findById(auctionId)
                .orElseThrow(() -> new AppException("Auction not found.", HttpStatus.NOT_FOUND));

        boolean isOwner = auction.getSeller().getId().equals(currentUser.getId());
        boolean isAdmin = currentUser.getRole() == UserRole.admin;
        if (!isOwner && !isAdmin) {
            throw new AppException("You can only edit your own auctions.", HttpStatus.FORBIDDEN);
        }

        if (auction.getStatus() == AuctionStatus.completed || auction.getStatus() == AuctionStatus.cancelled) {
            throw new AppException("Completed or cancelled auctions cannot be edited.", HttpStatus.BAD_REQUEST);
        }

        if (req == null) {
            return toListDto(auction);
        }

        boolean hasLockedFieldChanges = req.startingPrice() != null
                || req.minBidIncrement() != null
                || req.startTime() != null
                || req.endTime() != null;

        if (auction.getBidCount() > 0 && hasLockedFieldChanges) {
            throw new AppException(
                    "Starting price, bid increment, and schedule are locked after the first bid.",
                    HttpStatus.BAD_REQUEST
            );
        }

        if (req.title() != null) {
            String trimmed = req.title().trim();
            if (trimmed.length() < 10 || trimmed.length() > 120) {
                throw new AppException("Title must be between 10 and 120 characters.", HttpStatus.BAD_REQUEST);
            }
            auction.setTitle(trimmed);
        }
        if (req.description() != null) {
            String trimmed = req.description().trim();
            if (trimmed.length() < 20) {
                throw new AppException("Description must be at least 20 characters.", HttpStatus.BAD_REQUEST);
            }
            auction.setDescription(trimmed);
        }
        if (req.category() != null) {
            String trimmed = req.category().trim();
            if (trimmed.isEmpty()) {
                throw new AppException("Category is required.", HttpStatus.BAD_REQUEST);
            }
            auction.setCategory(trimmed);
        }
        if (req.itemCondition() != null) {
            String trimmed = req.itemCondition().trim();
            if (trimmed.isEmpty()) {
                throw new AppException("Item condition is required.", HttpStatus.BAD_REQUEST);
            }
            auction.setItemCondition(trimmed);
        }
        if (req.startingPrice() != null) {
            auction.setStartingPrice(parseDecimal(req.startingPrice(), MIN_STARTING_PRICE,
                    "Starting price must be at least ₹500."));
        }
        if (req.minBidIncrement() != null) {
            auction.setMinBidIncrement(parseDecimal(req.minBidIncrement(), MIN_BID_INCREMENT,
                    "Minimum bid increment must be at least ₹100."));
        }
        if (req.startTime() != null || req.endTime() != null) {
            Instant nextStart = req.startTime() != null ? parseInstant(req.startTime()) : auction.getStartTime();
            Instant nextEnd = req.endTime() != null ? parseInstant(req.endTime()) : auction.getEndTime();
            if (!nextEnd.isAfter(nextStart)) {
                throw new AppException("Auction end time must be after start time.", HttpStatus.BAD_REQUEST);
            }
            if (!nextEnd.isAfter(Instant.now())) {
                throw new AppException("Auction end time must be in the future.", HttpStatus.BAD_REQUEST);
            }
            auction.setStartTime(nextStart);
            auction.setEndTime(nextEnd);
            auction.setStatus(computeInitialStatus(nextStart, nextEnd));
        }

        Auction saved = auctionRepository.save(auction);
        return toListDto(saved);
    }

    @Transactional
    public AuctionDto cancelAuction(Long auctionId, UserPrincipal currentUser) {
        if (auctionId == null || auctionId <= 0) {
            throw new AppException("Invalid auction ID.", HttpStatus.BAD_REQUEST);
        }
        Auction auction = auctionRepository.findById(auctionId)
                .orElseThrow(() -> new AppException("Auction not found.", HttpStatus.NOT_FOUND));

        boolean isOwner = auction.getSeller().getId().equals(currentUser.getId());
        boolean isAdmin = currentUser.getRole() == UserRole.admin;
        if (!isOwner && !isAdmin) {
            throw new AppException("You can only cancel your own auctions.", HttpStatus.FORBIDDEN);
        }

        if (auction.getStatus() == AuctionStatus.completed) {
            throw new AppException("Completed auctions cannot be cancelled.", HttpStatus.BAD_REQUEST);
        }
        if (auction.getStatus() == AuctionStatus.cancelled) {
            throw new AppException("This auction is already cancelled.", HttpStatus.BAD_REQUEST);
        }
        if (!isAdmin && auction.getBidCount() > 0) {
            throw new AppException("Auctions with active bids cannot be cancelled by the seller.", HttpStatus.BAD_REQUEST);
        }

        auction.setStatus(AuctionStatus.cancelled);
        Auction saved = auctionRepository.save(auction);
        eventPublisher.publishEvent(new AuctionEndedEvent(
                saved.getId(),
                "cancelled",
                null,
                null,
                null,
                null,
                saved.getSeller().getId(),
                null
        ));
        return toListDto(saved);
    }

    private AuctionDto toListDto(Auction auction) {
        List<AuctionImageDto> images = auctionImageRepository
                .findByAuctionIdOrderByDisplayOrderAsc(auction.getId())
                .stream()
                .map(AuctionImageDto::from)
                .toList();
        return AuctionDto.fromList(
                auction,
                images,
                UserSummaryDto.from(auction.getSeller()),
                UserSummaryDto.from(auction.getWinner())
        );
    }

    private Specification<Auction> buildFilterSpec(
            String q,
            String category,
            AuctionStatus status,
            boolean excludeCancelledWhenNull,
            Long sellerId,
            String sort,
            String defaultSort
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (category != null && !category.isBlank() && !"all".equalsIgnoreCase(category.trim())) {
                predicates.add(cb.equal(root.get("category"), category.trim()));
            }
            if (sellerId != null) {
                predicates.add(cb.equal(root.get("seller").get("id"), sellerId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            } else if (excludeCancelledWhenNull) {
                predicates.add(cb.notEqual(root.get("status"), AuctionStatus.cancelled));
            }

            if (q != null && !q.trim().isEmpty()) {
                String pattern = "%" + q.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern),
                        cb.like(cb.lower(root.get("category")), pattern)
                ));
            }

            if (query != null && Long.class != query.getResultType() && long.class != query.getResultType()) {
                String effectiveSort = (sort == null || sort.isBlank()) ? defaultSort : sort.trim();
                Expression<BigDecimal> effectivePrice = cb.coalesce(
                        root.get("currentHighestBid"), root.get("startingPrice")
                );
                switch (effectiveSort) {
                    case "newest" -> query.orderBy(cb.desc(root.get("createdAt")));
                    case "price_low" -> query.orderBy(cb.asc(effectivePrice));
                    case "price_high" -> query.orderBy(cb.desc(effectivePrice));
                    case "most_bids" -> query.orderBy(cb.desc(root.get("bidCount")));
                    default -> query.orderBy(cb.asc(root.get("endTime")));
                }
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private AuctionStatus normalizeStatusFilter(String raw) {
        if (raw == null || raw.isBlank() || "all".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        String normalized = raw.trim().toLowerCase();
        if ("live".equals(normalized) || "ending_soon".equals(normalized)) {
            return AuctionStatus.active;
        }
        try {
            return AuctionStatus.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw new AppException("Invalid auction status filter.", HttpStatus.BAD_REQUEST);
        }
    }

    private AuctionStatus computeInitialStatus(Instant startTime, Instant endTime) {
        Instant now = Instant.now();
        if (now.isBefore(startTime)) return AuctionStatus.upcoming;
        if (!now.isBefore(endTime)) return AuctionStatus.completed;
        return AuctionStatus.active;
    }

    private BigDecimal parseDecimal(String raw, BigDecimal min, String errorMessage) {
        if (raw == null || raw.isBlank()) {
            throw new AppException(errorMessage, HttpStatus.BAD_REQUEST);
        }
        try {
            BigDecimal val = new BigDecimal(raw.trim());
            if (val.compareTo(min) < 0) {
                throw new AppException(errorMessage, HttpStatus.BAD_REQUEST);
            }
            return val;
        } catch (NumberFormatException ex) {
            throw new AppException(errorMessage, HttpStatus.BAD_REQUEST);
        }
    }

    private Instant parseInstant(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new AppException("Valid startTime and endTime dates are required.", HttpStatus.BAD_REQUEST);
        }
        try {
            return Instant.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            throw new AppException("Valid startTime and endTime dates are required.", HttpStatus.BAD_REQUEST);
        }
    }
}
