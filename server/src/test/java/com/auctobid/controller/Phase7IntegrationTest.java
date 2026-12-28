package com.auctobid.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.auctobid.entity.User;
import com.auctobid.entity.UserRole;
import com.auctobid.repository.UserRepository;
import com.auctobid.security.JwtTokenProvider;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class Phase7IntegrationTest {

    @TestConfiguration
    static class StubCloudinaryConfig {
        @Bean
        @Primary
        CloudinaryService stubCloudinaryServiceForPhase7() {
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

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void watchlistNotificationAndAdminFlowsWorkEndToEnd() throws Exception {
        String sellerToken = registerAndGetToken("seller");
        String buyerToken = registerAndGetToken("buyer");

        User admin = new User();
        admin.setFullName("Phase Seven Admin");
        admin.setEmail("phase7_admin_" + System.nanoTime() + "@auctobid.test");
        admin.setPasswordHash(passwordEncoder.encode("Password123!"));
        admin.setRole(UserRole.admin);
        admin.setIsActive(true);
        User savedAdmin = userRepository.save(admin);
        String adminToken = jwtTokenProvider.generateToken(savedAdmin.getId(), UserRole.admin);

        Instant start = Instant.now().minus(5, ChronoUnit.MINUTES);
        Instant end = Instant.now().plus(2, ChronoUnit.DAYS);

        MvcResult createResult = mockMvc.perform(multipart("/api/auctions")
                        .header("Authorization", "Bearer " + sellerToken)
                        .param("title", "Rare Collectible Fountain Pen Gold Nib")
                        .param("description", "Mint condition 18k gold nib fountain pen with original box.")
                        .param("category", "Collectibles")
                        .param("itemCondition", "Mint")
                        .param("startingPrice", "1000")
                        .param("minBidIncrement", "100")
                        .param("startTime", start.toString())
                        .param("endTime", end.toString()))
                .andExpect(status().isCreated())
                .andReturn();

        long auctionId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("data").path("auction").path("id").asLong();

        // 1. Watchlist add, list, remove
        mockMvc.perform(post("/api/watchlists/" + auctionId)
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/watchlists")
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.watchlist.length()").value(1));

        mockMvc.perform(delete("/api/watchlists/" + auctionId)
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // 2. Place bid -> generates seller notification; read notifications
        mockMvc.perform(post("/api/bids")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "auctionId": %d, "amount": 1000 }
                                """.formatted(auctionId)))
                .andExpect(status().isCreated());

        MvcResult notifResult = mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1))
                .andReturn();

        long notifId = objectMapper.readTree(notifResult.getResponse().getContentAsString())
                .path("data").path("notifications").get(0).path("id").asLong();

        mockMvc.perform(patch("/api/notifications/" + notifId + "/read")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.notification.isRead").value(true));

        mockMvc.perform(patch("/api/notifications/read-all")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // 3. Admin endpoints (buyer forbidden, admin allowed)
        mockMvc.perform(get("/api/admin/stats")
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/stats")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stats.totalUsers").isNumber());

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.users").isArray());

        mockMvc.perform(get("/api/admin/auctions")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.auctions").isArray());

        mockMvc.perform(delete("/api/admin/auctions/" + auctionId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.auction.status").value("cancelled"));
    }

    private String registerAndGetToken(String role) throws Exception {
        String email = "phase7_" + role + "_" + System.nanoTime() + "@auctobid.test";
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Phase Seven %s",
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
