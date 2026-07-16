package com.sanamuni.cache.core;

public final class CacheFactory {

    private CacheFactory() {
    }

    public static <K, V> Cache<K, V> create(EvictionPolicy policy, int capacity) {
        return switch (policy) {
            case LRU -> new LruCache<>(capacity);
            case LFU -> new LfuCache<>(capacity);
        };
    }
}
