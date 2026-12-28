package com.auctobid.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class CorsConfig {

    @Value("${auctobid.cors.allowed-origins:http://localhost:5173}")
    private String allowedOriginsRaw;

    @Value("${auctobid.environment:development}")
    private String environment;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        List<String> patterns = new ArrayList<>(Arrays.stream(allowedOriginsRaw.split(","))
                .map(String::trim)
                .map(origin -> origin.replaceAll("/+$", ""))
                .filter(origin -> !origin.isEmpty())
                .toList());

        if (patterns.isEmpty()) {
            patterns.add("http://localhost:5173");
        }

        if (!"production".equalsIgnoreCase(environment)) {
            patterns.add("http://localhost:*");
            patterns.add("https://*.ngrok-free.dev");
            patterns.add("https://*.ngrok-free.app");
            patterns.add("https://*.ngrok.app");
            patterns.add("https://*.ngrok.io");
        }

        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(patterns);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
