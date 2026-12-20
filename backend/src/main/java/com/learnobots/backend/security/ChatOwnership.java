package com.learnobots.backend.security;

import com.learnobots.backend.config.FrontendOrigins;
import com.learnobots.backend.repository.ChatSessionRepository;
import com.learnobots.backend.service.ForbiddenException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;

@Component
public class ChatOwnership {
    private static final String COOKIE = "learnobots_chat";
    private static final Duration LIFETIME = Duration.ofDays(30);
    private static final Pattern TOKEN = Pattern.compile("[0-9a-f]{64}");
    private final SecureRandom random = new SecureRandom();
    private final ChatSessionRepository sessions;
    private final boolean allowLoopbackHttp;
    private final FrontendOrigins frontendOrigins;

    public ChatOwnership(ChatSessionRepository sessions, FrontendOrigins frontendOrigins,
                         @Value("${chat.allow-loopback-http:false}") boolean allowLoopbackHttp) {
        this.sessions = sessions;
        this.frontendOrigins = frontendOrigins;
        this.allowLoopbackHttp = allowLoopbackHttp;
    }

    // Only this proof is passed to the service. The credential stays at the HTTP boundary.
    public record Owner(byte[] tokenHash, Instant expiresAt) {}

    public Owner forPost(HttpServletRequest request, boolean newSession, HttpHeaders response) {
        var origins = request.getHeaders(HttpHeaders.ORIGIN);
        if (!origins.hasMoreElements()) throw denied();
        String origin = origins.nextElement();
        if (origins.hasMoreElements() || !(frontendOrigins.allows(origin) || sameHttpsOrigin(request, origin))) {
            throw denied();
        }

        // Never replace the caller's credential on a continuation, even if it is invalid.
        return findOwner(request).orElseGet(() -> {
            if (!newSession) throw denied();
            byte[] bytes = new byte[32];
            random.nextBytes(bytes);
            String token = HexFormat.of().formatHex(bytes);
            ResponseCookie cookie = ResponseCookie.from(COOKIE, token)
                    .path("/api/chat").httpOnly(true).sameSite("Strict")
                    .secure(request.isSecure()).maxAge(LIFETIME).build();
            response.add(HttpHeaders.SET_COOKIE, cookie.toString());
            return new Owner(hash(token), Instant.now().plus(LIFETIME));
        });
    }

    public Owner requireOwner(HttpServletRequest request) {
        return findOwner(request).orElseThrow(ChatOwnership::denied);
    }

    private Optional<Owner> findOwner(HttpServletRequest request) {
        if (!request.isSecure() && !(allowLoopbackHttp
                && "localhost".equalsIgnoreCase(request.getServerName())
                && isLoopback(request.getLocalAddr()) && isLoopback(request.getRemoteAddr()))) {
            throw denied();
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return Optional.empty();
        String token = null;
        for (Cookie cookie : cookies) {
            if (!COOKIE.equals(cookie.getName())) continue;
            if (token != null) throw denied();
            token = cookie.getValue();
        }
        if (token == null || !TOKEN.matcher(token).matches()) return Optional.empty();
        byte[] digest = hash(token);
        return sessions.findActiveOwnerExpiry(digest, Instant.now())
                .map(expiry -> new Owner(digest, expiry));
    }

    private static boolean sameHttpsOrigin(HttpServletRequest request, String origin) {
        int port = request.getServerPort();
        return request.isSecure() && origin.equals("https://" + request.getServerName()
                + (port == 443 ? "" : ":" + port));
    }

    private static boolean isLoopback(String address) {
        try {
            return InetAddress.ofLiteral(address).isLoopbackAddress();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable.", e);
        }
    }

    public static ForbiddenException denied() {
        return new ForbiddenException("This chat is unavailable. Start a new chat.");
    }
}
