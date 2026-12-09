package com.shiwansh.urlshortener.controller;

import com.shiwansh.urlshortener.middleware.TokenBucketRateLimiter;
import com.shiwansh.urlshortener.model.Url;
import com.shiwansh.urlshortener.repository.UrlRepository;
import com.shiwansh.urlshortener.service.RedisCacheService;
import com.shiwansh.urlshortener.service.ZookeeperIdService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UrlController.class)
class UrlControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ZookeeperIdService zookeeperIdService;

    @MockBean
    private UrlRepository urlRepository;

    @MockBean
    private RedisCacheService redisCacheService;

    @MockBean
    private TokenBucketRateLimiter tokenBucketRateLimiter;

    @BeforeEach
    void setUp() throws Exception {
        when(tokenBucketRateLimiter.preHandle(any(), any(), any())).thenReturn(true);
    }

    @Test
    void healthCheckReturnsExpectedText() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string("heellp"));
    }

    @Test
    void createShortUrlReturnsCreatedResponse() throws Exception {
        when(zookeeperIdService.generateUniqueId()).thenReturn(1_000_001L);
        when(urlRepository.save(any(Url.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(post("/api/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"longUrl\":\"https://example.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.shortCode").value("0004c93"))
                .andExpect(jsonPath("$.shortUrl").value("http://localhost/api/0004c93"))
                .andExpect(jsonPath("$.longUrl").value("https://example.com"));

        verify(redisCacheService).setToCache("0004c93", "https://example.com");
    }

    @Test
    void createShortUrlRejectsMissingLongUrl() throws Exception {
        mockMvc.perform(post("/api/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Long URL is required"));
    }

    @Test
    void redirectUsesRedisCacheWhenPresent() throws Exception {
        when(redisCacheService.getFromCache("0004c93")).thenReturn("https://example.com");

        mockMvc.perform(get("/api/0004c93"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://example.com"));
    }

    @Test
    void redirectFallsBackToMongoAndRepopulatesCache() throws Exception {
        when(redisCacheService.getFromCache("0004c93")).thenReturn(null);
        when(urlRepository.findByShortCode("0004c93"))
                .thenReturn(Optional.of(new Url("0004c93", "https://example.com")));

        mockMvc.perform(get("/api/0004c93"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://example.com"));

        verify(redisCacheService).setToCache("0004c93", "https://example.com");
    }

    @Test
    void redirectReturns404WhenMissing() throws Exception {
        when(redisCacheService.getFromCache("unknown")).thenReturn(null);
        when(urlRepository.findByShortCode("unknown")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/unknown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Short URL not found"));
    }
}

