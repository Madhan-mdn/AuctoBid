package com.auctobid.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.auctobid.service.CloudinaryService;
import com.auctobid.service.CloudinaryService.UploadedImage;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BidControllerIntegrationTest {

    @TestConfiguration
    static class StubCloudinaryConfig {
        @Bean
        @Primary
        CloudinaryService stubCloudinaryServiceForBids() {
            return new CloudinaryService(null, null) {
                @Override
                public UploadedImage uploadImage(MultipartFile file) {
                    return new UploadedImage("https://res.cloudinary.com/demo/sample.jpg", "auctobid/auctions/sample");
                }
            };
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void biddingFlowEnforcesSelfBidGuardMinIncrementAndUpdatesAuction() throws Exception {
        String sellerToken = registerAndGetToken("seller");
        String buyer1Token = registerAndGetToken("buyer");
        String buyer2Token = registerAndGetToken("buyer");

        Instant start = Instant.now().minus(5, ChronoUnit.MINUTES);
        Instant end = Instant.now().plus(2, ChronoUnit.DAYS);

        MvcResult createResult = mockMvc.perform(multipart("/api/auctions")
                        .header("Authorization", "Bearer " + sellerToken)
                        .param("title", "Antique Brass Desk Clock For Collectors")
                        .param("description", "A finely preserved brass desk clock with original movement.")
                        .param("category", "Collectibles")
                        .param("itemCondition", "Good")
                        .param("startingPrice", "1000")
                        .param("minBidIncrement", "200")
                        .param("startTime", start.toString())
                        .param("endTime", end.toString()))
                .andExpect(status().isCreated())
                .andReturn();

        long auctionId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("data").path("auction").path("id").asLong();

        // 1. Seller cannot bid on own auction
        mockMvc.perform(post("/api/bids")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "auctionId": %d, "amount": 1000 }
                                """.formatted(auctionId)))
                .andExpect(status().isForbidden());

        // 2. Buyer 1 places valid opening bid
        mockMvc.perform(post("/api/bids")
                        .header("Authorization", "Bearer " + buyer1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "auctionId": %d, "amount": 1000 }
                                """.formatted(auctionId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.auction.currentHighestBid").value(1000))
                .andExpect(jsonPath("$.data.auction.bidCount").value(1));

        // 3. Buyer 2 bid below min increment (1100 < 1200) -> 409 Conflict
        mockMvc.perform(post("/api/bids")
                        .header("Authorization", "Bearer " + buyer2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "auctionId": %d, "amount": 1100 }
                                """.formatted(auctionId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));

        // 4. Buyer 2 outbids with 1200 -> 201 Created
        mockMvc.perform(post("/api/bids")
                        .header("Authorization", "Bearer " + buyer2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "auctionId": %d, "amount": 1200 }
                                """.formatted(auctionId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.auction.currentHighestBid").value(1200))
                .andExpect(jsonPath("$.data.auction.bidCount").value(2));

        // 5. Public & role-specific bid endpoints
        mockMvc.perform(get("/api/bids/auction/" + auctionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bids.length()").value(2));

        mockMvc.perform(get("/api/bids/recent"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activity").isArray());

        mockMvc.perform(get("/api/bids/my")
                        .header("Authorization", "Bearer " + buyer1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bids.length()").value(1));

        mockMvc.perform(get("/api/bids/seller")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bids.length()").value(2));
    }

    private String registerAndGetToken(String role) throws Exception {
        String email = "phase6_" + role + "_" + System.nanoTime() + "@auctobid.test";
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Phase Six %s",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "role": "%s"
                                }
                                """.formatted(role, email, role)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.path("data").path("token").asText();
    }
}
