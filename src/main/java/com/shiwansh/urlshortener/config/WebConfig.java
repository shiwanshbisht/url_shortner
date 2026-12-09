package com.shiwansh.urlshortener.config;

import com.shiwansh.urlshortener.middleware.TokenBucketRateLimiter;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Configures global CORS and registers the Token Bucket rate limiter on URL creation.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final TokenBucketRateLimiter tokenBucketRateLimiter;

    public WebConfig(TokenBucketRateLimiter tokenBucketRateLimiter) {
        this.tokenBucketRateLimiter = tokenBucketRateLimiter;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*");
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(tokenBucketRateLimiter)
                .addPathPatterns("/api/create");
    }
}

