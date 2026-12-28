package com.auctobid.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuctionControllerIntegrationTest {

    @TestConfiguration
    static class StubCloudinaryConfig {
        @Bean
        @Primary
        CloudinaryService stubCloudinaryService() {
            return new CloudinaryService(null, null) {
                @Override
                public UploadedImage uploadImage(MultipartFile file) {
                    return new UploadedImage(
                            "https://res.cloudinary.com/demo/image/upload/sample.jpg",
                            "auctobid/auctions/sample"
                    );
                }

                @Override
                public void deleteImage(String publicId) {
                    // no-op in tests
                }
            };
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void publicAuctionEndpointsReturnServerTimeAndCategories() throws Exception {
        mockMvc.perform(get("/api/auctions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.auctions").isArray())
                .andExpect(jsonPath("$.data.serverTime").isNotEmpty())
                .andExpect(jsonPath("$.data.pagination").exists());

        mockMvc.perform(get("/api/auctions/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.categories").isArray());

        mockMvc.perform(get("/api/auctions").param("status", "cancelled"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void sellerCanCreateUpdateViewAndCancelAuctionWhileBuyerIsForbidden() throws Exception {
        String sellerToken = registerAndGetToken("seller");
        String buyerToken = registerAndGetToken("buyer");

        Instant start = Instant.now().minus(5, ChronoUnit.MINUTES);
        Instant end = Instant.now().plus(2, ChronoUnit.DAYS);

        MockMultipartFile imageFile = new MockMultipartFile(
                "images",
                "watch.jpg",
                "image/jpeg",
                "fake-image-bytes".getBytes()
        );

        // Buyer cannot create auction
        mockMvc.perform(multipart("/api/auctions")
                        .file(imageFile)
                        .header("Authorization", "Bearer " + buyerToken)
                        .param("title", "Vintage Mechanical Chronograph Watch")
                        .param("description", "A pristine mechanical chronograph in working condition.")
                        .param("category", "Watches")
                        .param("itemCondition", "Mint")
                        .param("startingPrice", "1000")
                        .param("minBidIncrement", "100")
                        .param("startTime", start.toString())
                        .param("endTime", end.toString()))
                .andExpect(status().isForbidden());

        // Seller creates auction
        MvcResult createResult = mockMvc.perform(multipart("/api/auctions")
                        .file(imageFile)
                        .header("Authorization", "Bearer " + sellerToken)
                        .param("title", "Vintage Mechanical Chronograph Watch")
                        .param("description", "A pristine mechanical chronograph in working condition.")
                        .param("category", "Watches")
                        .param("itemCondition", "Mint")
                        .param("startingPrice", "1000")
                        .param("minBidIncrement", "100")
                        .param("startTime", start.toString())
                        .param("endTime", end.toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.auction.status").value("active"))
                .andExpect(jsonPath("$.data.auction.images[0].isPrimary").value(true))
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long auctionId = createdJson.path("data").path("auction").path("id").asLong();

        // Detail & Related
        mockMvc.perform(get("/api/auctions/" + auctionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.auction.id").value(auctionId))
                .andExpect(jsonPath("$.data.serverTime").isNotEmpty());

        mockMvc.perform(get("/api/auctions/" + auctionId + "/related"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.auctions").isArray());

        // Seller My Auctions
        mockMvc.perform(get("/api/auctions/my")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stats.totalListings").value(1))
                .andExpect(jsonPath("$.data.stats.liveCount").value(1));

        // Seller Update
        mockMvc.perform(patch("/api/auctions/" + auctionId)
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Updated Vintage Chronograph Watch"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.auction.title").value("Updated Vintage Chronograph Watch"));

        // Seller Cancel
        mockMvc.perform(delete("/api/auctions/" + auctionId)
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.auction.status").value("cancelled"));
    }

    private String registerAndGetToken(String role) throws Exception {
        String email = "phase5_" + role + "_" + System.nanoTime() + "@auctobid.test";
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Phase Five %s",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "role": "%s"
                                }
                                """.formatted(role, email, role)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("token").asText();
    }
}
