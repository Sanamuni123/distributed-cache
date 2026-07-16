package com.sanamuni.cache.core;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LruCacheTest {

    @Test
    void returnsEmptyForMissingKey() {
        LruCache<String, String> cache = new LruCache<>(2);
        assertThat(cache.get("missing")).isEmpty();
    }

    @Test
    void putThenGetReturnsValue() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        assertThat(cache.get("a")).contains(1);
    }

    @Test
    void evictsLeastRecentlyUsedWhenOverCapacity() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3); // evicts "a" (least recently used)

        assertThat(cache.get("a")).isEmpty();
        assertThat(cache.get("b")).contains(2);
        assertThat(cache.get("c")).contains(3);
        assertThat(cache.size()).isEqualTo(2);
    }

    @Test
    void getRefreshesRecencyAndProtectsFromEviction() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a"); // "a" is now most recently used; "b" becomes LRU
        cache.put("c", 3); // evicts "b", not "a"

        assertThat(cache.get("a")).contains(1);
        assertThat(cache.get("b")).isEmpty();
        assertThat(cache.get("c")).contains(3);
    }

    @Test
    void updatingExistingKeyRefreshesRecencyWithoutGrowingSize() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("a", 100); // update, "a" now most recent
        cache.put("c", 3); // evicts "b"

        assertThat(cache.size()).isEqualTo(2);
        assertThat(cache.get("a")).contains(100);
        assertThat(cache.get("b")).isEmpty();
    }

    @Test
    void removeDeletesEntry() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.remove("a");
        assertThat(cache.get("a")).isEmpty();
        assertThat(cache.size()).isZero();
    }

    @Test
    void rejectsNonPositiveCapacity() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> new LruCache<>(0));
    }
}
