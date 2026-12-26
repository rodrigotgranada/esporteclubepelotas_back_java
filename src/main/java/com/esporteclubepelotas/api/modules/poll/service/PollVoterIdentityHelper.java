package com.esporteclubepelotas.api.modules.poll.service;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Helper responsável por identificar de forma anônima e segura navegadores e IPs
 * em enquetes abertas ao público, mantendo conformidade com LGPD (apenas hashes SHA-256).
 */
@Component
public class PollVoterIdentityHelper {

    public static final String VOTER_COOKIE_NAME = "ecp_poll_voter";
    public static final String VOTER_HEADER_NAME = "X-Poll-Voter-Token";
    public static final int MAX_VOTES_PER_IP_PER_POLL = 5;
    private static final int MAX_VOTER_NAME_LENGTH = 120;
    private static final int MAX_TOKEN_LENGTH = 128;
    private static final Pattern SAFE_TOKEN_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{8,128}$");

    @Value("${app.encryption.secret:ecpelotas-poll-secret-fallback}")
    private String secretPepper;

    @Value("${app.cookie.secure:false}")
    private boolean cookieSecure;

    @Value("${app.cookie.domain:}")
    private String cookieDomain;

    @Value("${app.cookie.same-site:Lax}")
    private String cookieSameSite;

    public String normalizeVoterName(String rawName) {
        if (rawName == null) return null;
        String collapsed = rawName.replaceAll("[\\p{Cntrl}&&[^\r\n\t]]", "")
                .trim()
                .replaceAll("\\s{2,}", " ");
        if (collapsed.isEmpty()) return null;
        return collapsed.length() > MAX_VOTER_NAME_LENGTH
                ? collapsed.substring(0, MAX_VOTER_NAME_LENGTH)
                : collapsed;
    }

    public String extractCookieToken(HttpServletRequest request) {
        if (request == null || request.getCookies() == null) return null;
        for (Cookie cookie : request.getCookies()) {
            if (VOTER_COOKIE_NAME.equals(cookie.getName())) {
                return sanitizeToken(cookie.getValue());
            }
        }
        return null;
    }

    public String extractHeaderToken(HttpServletRequest request) {
        if (request == null) return null;
        return sanitizeToken(request.getHeader(VOTER_HEADER_NAME));
    }

    public List<String> collectVoterTokenHashes(HttpServletRequest request) {
        List<String> hashes = new ArrayList<>();
        String cookieToken = extractCookieToken(request);
        if (cookieToken != null) {
            hashes.add(hashValue("token:" + cookieToken));
        }
        String headerToken = extractHeaderToken(request);
        if (headerToken != null) {
            String headerHash = hashValue("token:" + headerToken);
            if (!hashes.contains(headerHash)) {
                hashes.add(headerHash);
            }
        }
        return hashes;
    }

    public String resolveOrCreateVoterToken(HttpServletRequest request, String bodyDeviceToken) {
        String cookieToken = extractCookieToken(request);
        if (cookieToken != null) {
            return cookieToken;
        }
        String cleanBody = sanitizeToken(bodyDeviceToken);
        if (cleanBody != null) {
            return cleanBody;
        }
        String headerToken = extractHeaderToken(request);
        if (headerToken != null) {
            return headerToken;
        }
        return UUID.randomUUID().toString();
    }

    public String hashToken(String token) {
        String clean = sanitizeToken(token);
        return clean != null ? hashValue("token:" + clean) : null;
    }

    public String hashIp(HttpServletRequest request) {
        String remoteAddr = (request != null && request.getRemoteAddr() != null && !request.getRemoteAddr().isBlank())
                ? request.getRemoteAddr().trim()
                : "127.0.0.1";
        return hashValue("ip:" + remoteAddr);
    }

    public void attachVoterCookie(HttpServletResponse response, String voterToken) {
        if (response == null || voterToken == null || voterToken.isBlank()) return;
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(VOTER_COOKIE_NAME, voterToken)
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/")
                .maxAge(Duration.ofDays(365))
                .sameSite(cookieSameSite != null && !cookieSameSite.isBlank() ? cookieSameSite.trim() : "Lax");

        if (cookieDomain != null && !cookieDomain.isBlank()) {
            builder.domain(cookieDomain.trim());
        }

        response.addHeader(HttpHeaders.SET_COOKIE, builder.build().toString());
    }

    private String sanitizeToken(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_TOKEN_LENGTH) return null;
        return SAFE_TOKEN_PATTERN.matcher(trimmed).matches() ? trimmed : null;
    }

    private String hashValue(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] encoded = digest.digest((secretPepper + ":" + input).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(encoded);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponível na JVM.", ex);
        }
    }
}
