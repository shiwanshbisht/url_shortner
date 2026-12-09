package com.shiwansh.urlshortener.middleware;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TokenBucketRateLimiterTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private TokenBucketRateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        rateLimiter = new TokenBucketRateLimiter(redisTemplate, new ObjectMapper(), 10, 600);
    }

    @Test
    void allowsRequestWhenTokensAvailable() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/create");
        request.setRemoteAddr("127.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(valueOperations.get("bucket:tokens:127.0.0.1")).thenReturn(null);
        when(valueOperations.get("bucket:lastRefill:127.0.0.1")).thenReturn(null);

        boolean allowed = rateLimiter.preHandle(request, response, new Object());

        assertTrue(allowed);
        verify(valueOperations).set("bucket:tokens:127.0.0.1", "9.0");
        verify(valueOperations).set(eq("bucket:lastRefill:127.0.0.1"), anyString());
    }

    @Test
    void blocksRequestWhenBucketEmpty() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/create");
        request.setRemoteAddr("127.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        long now = Instant.now().getEpochSecond();
        when(valueOperations.get("bucket:tokens:127.0.0.1")).thenReturn("0");
        when(valueOperations.get("bucket:lastRefill:127.0.0.1")).thenReturn(String.valueOf(now));

        boolean allowed = rateLimiter.preHandle(request, response, new Object());

        assertFalse(allowed);
        assertEquals(429, response.getStatus());
        assertTrue(response.getContentAsString().contains("Rate limit exceeded"));
    }
}

