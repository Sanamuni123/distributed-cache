package com.sanamuni.cache.core;

import java.util.Optional;

/**
 * A fixed-capacity key-value cache with a pluggable eviction policy.
 * All operations are documented O(1) amortized time in their implementations.
 */
public interface Cache<K, V> {

    Optional<V> get(K key);

    void put(K key, V value);

    void remove(K key);

    int size();

    int capacity();
}
