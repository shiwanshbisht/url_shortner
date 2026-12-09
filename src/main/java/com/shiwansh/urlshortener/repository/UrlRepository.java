package com.shiwansh.urlshortener.repository;

import com.shiwansh.urlshortener.model.Url;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

/**
 * Spring Data MongoDB repository for URL documents.
 */
public interface UrlRepository extends MongoRepository<Url, String> {

    Optional<Url> findByShortCode(String shortCode);
}

