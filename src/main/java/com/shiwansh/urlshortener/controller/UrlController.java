package com.shiwansh.urlshortener.controller;

import com.shiwansh.urlshortener.dto.ShortenRequest;
import com.shiwansh.urlshortener.dto.ShortenResponse;
import com.shiwansh.urlshortener.model.Url;
import com.shiwansh.urlshortener.repository.UrlRepository;
import com.shiwansh.urlshortener.service.RedisCacheService;
import com.shiwansh.urlshortener.service.ZookeeperIdService;
import com.shiwansh.urlshortener.util.Base62Encoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.Map;
import java.util.Optional;

/**
 * REST endpoints for health checks, creating short URLs, and redirecting short codes.
 */
@RestController
public class UrlController {

    private static final Logger log = LoggerFactory.getLogger(UrlController.class);

    private final ZookeeperIdService zookeeperIdService;
    private final UrlRepository urlRepository;
    private final RedisCacheService redisCacheService;
    private final String configuredBaseUrl;

    public UrlController(
            ZookeeperIdService zookeeperIdService,
            UrlRepository urlRepository,
            RedisCacheService redisCacheService,
            @Value("${app.base-url:}") String configuredBaseUrl) {
        this.zookeeperIdService = zookeeperIdService;
        this.urlRepository = urlRepository;
        this.redisCacheService = redisCacheService;
        this.configuredBaseUrl = configuredBaseUrl;
    }

    @GetMapping("/")
    public String healthCheck() {
        return "heellp";
    }

    @PostMapping("/api/create")
    public ResponseEntity<?> shortenUrl(@RequestBody(required = false) ShortenRequest request) {
        if (request == null || request.longUrl() == null || request.longUrl().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Long URL is required"));
        }

        try {
            long uniqueId = zookeeperIdService.generateUniqueId();
            String shortCode = Base62Encoder.encode(uniqueId);

            Url newUrl = new Url(shortCode, request.longUrl());
            urlRepository.save(newUrl);

            redisCacheService.setToCache(shortCode, request.longUrl());

            String baseUrl = resolveBaseUrl();
            String shortUrl = baseUrl + "/api/" + shortCode;

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(new ShortenResponse(shortCode, shortUrl, request.longUrl()));
        } catch (Exception ex) {
            log.error("Error creating short URL: {}", ex.getMessage(), ex);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Server Error"));
        }
    }

    @GetMapping("/api/{shortCode}")
    public ResponseEntity<?> redirectToLongUrl(@PathVariable String shortCode) {
        try {
            String cachedUrl = redisCacheService.getFromCache(shortCode);
            if (cachedUrl != null) {
                return ResponseEntity.status(HttpStatus.FOUND)
                        .header(HttpHeaders.LOCATION, cachedUrl)
                        .build();
            }

            Optional<Url> urlOptional = urlRepository.findByShortCode(shortCode);
            if (urlOptional.isEmpty()) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("message", "Short URL not found"));
            }

            String longUrl = urlOptional.get().getLongUrl();
            redisCacheService.setToCache(shortCode, longUrl);

            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(URI.create(longUrl))
                    .build();
        } catch (Exception ex) {
            log.error("Error redirecting short code {}: {}", shortCode, ex.getMessage(), ex);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Server error"));
        }
    }

    private String resolveBaseUrl() {
        if (configuredBaseUrl != null && !configuredBaseUrl.isBlank()) {
            return configuredBaseUrl.replaceAll("/+$", "");
        }
        return ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
    }
}

