package com.shiwansh.urlshortener.dto;

/**
 * Request payload for creating a shortened URL.
 */
public record ShortenRequest(String longUrl) {
}

