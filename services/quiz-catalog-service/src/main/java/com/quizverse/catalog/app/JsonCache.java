package com.quizverse.catalog.app;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.function.Supplier;

/** Cache-aside on Redis with JSON values. Redis failures degrade gracefully to the database. */
@Component
public class JsonCache {

    private static final Logger log = LoggerFactory.getLogger(JsonCache.class);
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public JsonCache(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    public <T> T get(String key, TypeReference<T> type, Duration ttl, Supplier<T> loader) {
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                return mapper.readValue(cached, type);
            }
        } catch (Exception e) {
            log.warn("Cache read failed for {}: {}", key, e.getMessage());
        }
        T value = loader.get();
        try {
            redis.opsForValue().set(key, mapper.writeValueAsString(value), ttl);
        } catch (Exception e) {
            log.warn("Cache write failed for {}: {}", key, e.getMessage());
        }
        return value;
    }

    public void evict(String... keys) {
        try {
            for (String k : keys) {
                redis.delete(k);
            }
        } catch (Exception e) {
            log.warn("Cache evict failed: {}", e.getMessage());
        }
    }
}
