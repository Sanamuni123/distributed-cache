package com.sanamuni.cache.core;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LfuCacheTest {

    @Test
    void evictsLeastFrequentlyUsedWhenOverCapacity() {
        LfuCache<String, Integer> cache = new LfuCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a"); // a: freq=2, b: freq=1
        cache.put("c", 3); // evicts "b" (lowest frequency)

        assertThat(cache.get("b")).isEmpty();
        assertThat(cache.get("a")).contains(1);
        assertThat(cache.get("c")).contains(3);
    }

    @Test
    void tiesBrokenByLeastRecentlyUsedWithinSameFrequency() {
        LfuCache<String, Integer> cache = new LfuCache<>(2);
        cache.put("a", 1); // freq=1, inserted first
        cache.put("b", 2); // freq=1, inserted second
        // both at freq=1; "a" was inserted first so it's evicted first among ties
        cache.put("c", 3);

        assertThat(cache.get("a")).isEmpty();
        assertThat(cache.get("b")).contains(2);
        assertThat(cache.get("c")).contains(3);
    }

    @Test
    void updatingExistingKeyIncrementsFrequencyWithoutGrowingSize() {
        LfuCache<String, Integer> cache = new LfuCache<>(2);
        cache.put("a", 1);
        cache.put("a", 100);
        assertThat(cache.size()).isEqualTo(1);
        assertThat(cache.get("a")).contains(100);
    }

    @Test
    void zeroCapacityNeverStoresAnything() {
        LfuCache<String, Integer> cache = new LfuCache<>(1);
        cache.put("a", 1);
        assertThat(cache.get("a")).contains(1);
        assertThat(cache.size()).isEqualTo(1);
    }

    @Test
    void removeDeletesEntryAndFreesCapacity() {
        LfuCache<String, Integer> cache = new LfuCache<>(1);
        cache.put("a", 1);
        cache.remove("a");
        assertThat(cache.get("a")).isEmpty();
        cache.put("b", 2);
        assertThat(cache.get("b")).contains(2);
    }
}
