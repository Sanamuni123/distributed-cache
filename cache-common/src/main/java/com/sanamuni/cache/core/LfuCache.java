package com.sanamuni.cache.core;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Least-Frequently-Used cache, O(1) get/put (the classic LeetCode-460 technique).
 *
 * Two maps do the work:
 * - {@code entries}: key -> Entry(value, frequency) for O(1) lookup.
 * - {@code frequencyBuckets}: frequency -> ordered set of keys currently at that
 *   frequency. A {@link LinkedHashSet} preserves insertion order within a bucket,
 *   which gives LRU as the tie-breaker among equally-frequent keys (matches real
 *   cache semantics: "least frequently used, and among ties, least recently used").
 *
 * {@code minFrequency} tracks the smallest non-empty bucket so eviction is O(1)
 * instead of scanning for the minimum.
 */
public class LfuCache<K, V> implements Cache<K, V> {

    private static final class Entry<V> {
        V value;
        int frequency = 1;

        Entry(V value) {
            this.value = value;
        }
    }

    private final int capacity;
    private final Map<K, Entry<V>> entries = new HashMap<>();
    private final Map<Integer, LinkedHashSet<K>> frequencyBuckets = new HashMap<>();
    private int minFrequency = 0;
    private final ReentrantLock lock = new ReentrantLock();

    public LfuCache(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        this.capacity = capacity;
    }

    @Override
    public Optional<V> get(K key) {
        lock.lock();
        try {
            Entry<V> entry = entries.get(key);
            if (entry == null) {
                return Optional.empty();
            }
            touch(key, entry);
            return Optional.of(entry.value);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void put(K key, V value) {
        lock.lock();
        try {
            if (capacity == 0) {
                return;
            }
            Entry<V> existing = entries.get(key);
            if (existing != null) {
                existing.value = value;
                touch(key, existing);
                return;
            }

            if (entries.size() >= capacity) {
                evictLeastFrequent();
            }

            Entry<V> entry = new Entry<>(value);
            entries.put(key, entry);
            frequencyBuckets.computeIfAbsent(1, f -> new LinkedHashSet<>()).add(key);
            minFrequency = 1;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void remove(K key) {
        lock.lock();
        try {
            Entry<V> entry = entries.remove(key);
            if (entry != null) {
                removeFromBucket(key, entry.frequency);
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public int size() {
        lock.lock();
        try {
            return entries.size();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public int capacity() {
        return capacity;
    }

    private void touch(K key, Entry<V> entry) {
        int oldFrequency = entry.frequency;
        removeFromBucket(key, oldFrequency);

        entry.frequency++;
        frequencyBuckets.computeIfAbsent(entry.frequency, f -> new LinkedHashSet<>()).add(key);

        if (oldFrequency == minFrequency && !frequencyBuckets.containsKey(oldFrequency)) {
            minFrequency++;
        }
    }

    private void evictLeastFrequent() {
        LinkedHashSet<K> bucket = frequencyBuckets.get(minFrequency);
        if (bucket == null || bucket.isEmpty()) {
            return;
        }
        K evictKey = bucket.iterator().next();
        bucket.remove(evictKey);
        entries.remove(evictKey);
    }

    private void removeFromBucket(K key, int frequency) {
        LinkedHashSet<K> bucket = frequencyBuckets.get(frequency);
        if (bucket == null) {
            return;
        }
        bucket.remove(key);
        if (bucket.isEmpty()) {
            frequencyBuckets.remove(frequency);
        }
    }
}
