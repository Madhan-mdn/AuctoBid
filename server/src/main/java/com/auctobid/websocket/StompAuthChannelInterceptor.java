package com.auctobid.websocket;

import com.auctobid.security.CustomUserDetailsService;
import com.auctobid.security.JwtTokenProvider;
import com.auctobid.security.UserPrincipal;
import io.jsonwebtoken.Claims;
import java.security.Principal;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private final JwtTokenProvider jwtTokenProvider;
    private final CustomUserDetailsService userDetailsService;

    public StompAuthChannelInterceptor(
            JwtTokenProvider jwtTokenProvider,
            CustomUserDetailsService userDetailsService
    ) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.userDetailsService = userDetailsService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            String token = extractToken(accessor);
            if (token != null && !token.isBlank()) {
                try {
                    Claims claims = jwtTokenProvider.parseClaims(token);
                    Long userId = jwtTokenProvider.extractUserId(claims);
                    if (userId != null) {
                        UserPrincipal user = userDetailsService.loadUserById(userId);
                        if (user.isActive()) {
                            accessor.setUser(new StompUserPrincipal(
                                    String.valueOf(user.getId()),
                                    user.getRole().name()
                            ));
                        }
                    }
                } catch (Exception ignored) {
                    // Guest connection remains unauthenticated for public auction rooms
                }
            }
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            String destination = accessor.getDestination();
            if ("/topic/admins".equals(destination)) {
                Principal user = accessor.getUser();
                if (!(user instanceof StompUserPrincipal stompUser) || !"admin".equals(stompUser.role())) {
                    throw new AccessDeniedException("Admin role required to subscribe to admin events.");
                }
            }
        }

        return message;
    }

    private String extractToken(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7).trim();
        }
        String tokenHeader = accessor.getFirstNativeHeader("token");
        return tokenHeader != null ? tokenHeader.trim() : null;
    }

    public record StompUserPrincipal(String name, String role) implements Principal {
        @Override
        public String getName() {
            return name;
        }
    }
}
