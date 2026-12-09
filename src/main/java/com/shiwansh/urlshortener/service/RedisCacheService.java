package com.shiwansh.urlshortener.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Redis cache helper for storing and retrieving shortened URL mappings.
 */
@Service
public class RedisCacheService {

    private static final Logger log = LoggerFactory.getLogger(RedisCacheService.class);

    private final StringRedisTemplate redisTemplate;
    private final Duration cacheTtl;

    public RedisCacheService(
            StringRedisTemplate redisTemplate,
            @Value("${app.cache.ttl-seconds:3600}") long ttlSeconds) {
        this.redisTemplate = redisTemplate;
        this.cacheTtl = Duration.ofSeconds(ttlSeconds);
    }

    public String getFromCache(String key) {
        try {
            return redisTemplate.opsForValue().get(key);
        } catch (Exception ex) {
            log.error("Redis GET error for key {}: {}", key, ex.getMessage());
            return null;
        }
    }

    public void setToCache(String key, String value) {
        try {
            redisTemplate.opsForValue().set(key, value, cacheTtl);
        } catch (Exception ex) {
            log.error("Redis SET error for key {}: {}", key, ex.getMessage());
        }
    }

    public void deleteFromCache(String key) {
        try {
            redisTemplate.delete(key);
        } catch (Exception ex) {
            log.error("Redis DELETE error for key {}: {}", key, ex.getMessage());
        }
    }
}

