package com.sanamuni.cache.node;

import com.sanamuni.cache.core.Cache;
import com.sanamuni.cache.core.CacheFactory;
import com.sanamuni.cache.core.EvictionPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CacheNodeConfig {

    @Bean
    public Cache<String, String> cache(
            @Value("${cache.capacity}") int capacity,
            @Value("${cache.eviction-policy}") EvictionPolicy evictionPolicy) {
        return CacheFactory.create(evictionPolicy, capacity);
    }
}
