package com.shiwansh.urlshortener.dto;

/**
 * Response payload returned after creating a shortened URL.
 */
public record ShortenResponse(String shortCode, String shortUrl, String longUrl) {
}

