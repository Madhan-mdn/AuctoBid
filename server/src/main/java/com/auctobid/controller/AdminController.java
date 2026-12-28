package com.auctobid.controller;

import com.auctobid.dto.ApiResponse;
import com.auctobid.dto.auth.UserDto;
import com.auctobid.security.UserPrincipal;
import com.auctobid.service.AdminService;
import com.auctobid.service.AdminService.ToggleUserResult;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<Map<String, Map<String, Long>>>> getAdminStats() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of("stats", adminService.getAdminStats())));
    }

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<Map<String, List<UserDto>>>> getAllUsers() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of("users", adminService.getAllUsers())));
    }

    @PatchMapping("/users/{id}/status")
    public ResponseEntity<ApiResponse<Map<String, UserDto>>> toggleUserStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id
    ) {
        ToggleUserResult result = adminService.toggleUserStatus(principal.getId(), id);
        String message = result.isActive() ? "User reactivated." : "User suspended.";
        return ResponseEntity.ok(ApiResponse.ok(message, Map.of("user", result.user())));
    }

    @GetMapping("/auctions")
    public ResponseEntity<ApiResponse<Map<String, List<Map<String, Object>>>>> getAllAuctions() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of("auctions", adminService.getAllAuctionsAdmin())));
    }

    @DeleteMapping("/auctions/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> removeAuction(@PathVariable Long id) {
        Map<String, Object> data = adminService.removeAuctionAdmin(id);
        return ResponseEntity.ok(ApiResponse.ok("Auction listing cancelled by admin.", data));
    }
}
