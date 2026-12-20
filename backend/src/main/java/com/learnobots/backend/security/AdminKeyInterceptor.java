package com.learnobots.backend.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
public class AdminKeyInterceptor implements HandlerInterceptor {

    private final byte[] expected;

    public AdminKeyInterceptor(@Value("${admin.api.key:}") String key) {
        this.expected = (key == null ? "" : key.trim()).getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public boolean preHandle(HttpServletRequest request,
                             HttpServletResponse response,
                             Object handler) throws Exception {

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        response.setHeader("Cache-Control", "no-store");
        String given = request.getHeader("X-Admin-Key");
        boolean ok = expected.length > 0
                && given != null
                && MessageDigest.isEqual(expected,
                        given.trim().getBytes(StandardCharsets.UTF_8));

        if (!ok) {
            response.setStatus(401);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Admin key is missing or wrong.\"}");
            return false;
        }
        return true;
    }
}