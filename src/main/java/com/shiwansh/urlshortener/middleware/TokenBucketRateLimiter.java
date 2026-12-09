package com.shiwansh.urlshortener.middleware;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;

/**
 * Redis-backed Token Bucket rate limiter applied to URL creation requests.
 */
@Component
public class TokenBucketRateLimiter implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(TokenBucketRateLimiter.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final int maxTokens;
    private final double refillRatePerSecond;

    public TokenBucketRateLimiter(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            @Value("${app.rate-limit.max-tokens:10}") int maxTokens,
            @Value("${app.rate-limit.refill-interval-seconds:600}") long refillIntervalSeconds) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.maxTokens = maxTokens;
        this.refillRatePerSecond = 1.0 / refillIntervalSeconds;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        try {
            String userKey = resolveClientIp(request);
            String tokensKey = "bucket:tokens:" + userKey;
            String timestampKey = "bucket:lastRefill:" + userKey;
            long now = Instant.now().getEpochSecond();

            double tokens = parseDoubleOrDefault(redisTemplate.opsForValue().get(tokensKey), maxTokens);
            long lastRefill = parseLongOrDefault(redisTemplate.opsForValue().get(timestampKey), now);

            long elapsed = Math.max(0L, now - lastRefill);
            tokens = Math.min(maxTokens, tokens + elapsed * refillRatePerSecond);

            if (tokens < 1.0) {
                long nextRefillIn = (long) Math.ceil((1.0 - tokens) / refillRatePerSecond);
                writeJsonError(
                        response,
                        HttpStatus.TOO_MANY_REQUESTS,
                        Map.of(
                                "success", false,
                                "message", "Rate limit exceeded. Try again after " + nextRefillIn + " seconds."
                        )
                );
                return false;
            }

            tokens -= 1.0;
            log.debug("Tokens left for {}: {} after consuming one", userKey, String.format("%.2f", tokens));

            redisTemplate.opsForValue().set(tokensKey, Double.toString(tokens));
            redisTemplate.opsForValue().set(timestampKey, Long.toString(now));
            return true;
        } catch (Exception ex) {
            log.error("Rate limiter error: {}", ex.getMessage());
            writeJsonError(
                    response,
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    Map.of("message", "Internal Server Error")
            );
            return false;
        }
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private double parseDoubleOrDefault(String value, double fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            double parsed = Double.parseDouble(value);
            return Double.isNaN(parsed) ? fallback : parsed;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private long parseLongOrDefault(String value, long fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private void writeJsonError(HttpServletResponse response, HttpStatus status, Map<String, Object> body)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), body);
    }
}

