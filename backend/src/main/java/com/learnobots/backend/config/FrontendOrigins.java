package com.learnobots.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.net.URI;
import java.util.Arrays;
import java.util.List;

@Component
public class FrontendOrigins implements WebMvcConfigurer {
    private final List<String> allowed;

    public FrontendOrigins(@Value("${app.frontend-origins:http://localhost:5173}") String configured) {
        allowed = Arrays.stream(configured.split(",", -1)).map(String::trim).map(FrontendOrigins::validate).toList();
    }

    private static String validate(String origin) {
        URI uri = URI.create(origin);
        boolean https = "https".equals(uri.getScheme());
        boolean local = "http".equals(uri.getScheme()) && "localhost".equals(uri.getHost());
        if (!(https || local) || uri.getHost() == null || uri.getUserInfo() != null || uri.getPort() > 65535
                || !uri.getPath().isEmpty() || uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("Expected an explicit HTTPS or localhost frontend origin.");
        }
        return origin;
    }

    public boolean allows(String origin) {
        return allowed.contains(origin);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String[] origins = allowed.toArray(String[]::new);
        registry.addMapping("/api/chat/**").allowedOrigins(origins).allowCredentials(true)
                .allowedMethods("GET", "POST").allowedHeaders("Content-Type");
        registry.addMapping("/api/admin/**").allowedOrigins(origins)
                .allowedMethods("GET", "POST", "PUT", "DELETE").allowedHeaders("Content-Type", "X-Admin-Key");
        registry.addMapping("/api/courses/**").allowedOrigins(origins).allowedMethods("GET");
        registry.addMapping("/api/learners").allowedOrigins(origins).allowedMethods("GET");
        registry.addMapping("/api/learners/*/recommendations").allowedOrigins(origins).allowedMethods("GET");
        registry.addMapping("/api/learners/*/dashboard").allowedOrigins(origins).allowedMethods("GET");
        registry.addMapping("/api/learners/*/progress/**").allowedOrigins(origins)
                .allowedMethods("GET", "PUT").allowedHeaders("Content-Type");
        registry.addMapping("/api/learners/*/courses/*/progress/**").allowedOrigins(origins)
                .allowedMethods("GET", "PUT").allowedHeaders("Content-Type");
        registry.addMapping("/api/health").allowedOrigins(origins).allowedMethods("GET");
    }
}
