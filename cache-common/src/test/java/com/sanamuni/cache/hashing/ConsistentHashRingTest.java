package com.sanamuni.cache.hashing;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class ConsistentHashRingTest {

    @Test
    void emptyRingReturnsNoNode() {
        ConsistentHashRing<String> ring = new ConsistentHashRing<>(Function.identity());
        assertThat(ring.getNode("any-key")).isEmpty();
    }

    @Test
    void sameKeyAlwaysMapsToSameNode() {
        ConsistentHashRing<String> ring = new ConsistentHashRing<>(Function.identity());
        ring.addNode("node-1");
        ring.addNode("node-2");
        ring.addNode("node-3");

        String first = ring.getNode("user:42").orElseThrow();
        for (int i = 0; i < 100; i++) {
            assertThat(ring.getNode("user:42")).contains(first);
        }
    }

    @Test
    void distributesKeysReasonablyEvenlyAcrossNodes() {
        ConsistentHashRing<String> ring = new ConsistentHashRing<>(Function.identity());
        ring.addNode("node-1");
        ring.addNode("node-2");
        ring.addNode("node-3");

        Map<String, Integer> counts = new HashMap<>();
        int totalKeys = 9000;
        for (int i = 0; i < totalKeys; i++) {
            String owner = ring.getNode("key-" + i).orElseThrow();
            counts.merge(owner, 1, Integer::sum);
        }

        // With 150 virtual nodes per physical node, distribution should be roughly
        // even (within +/-25% of the ideal 1/3 share) — not a hard guarantee for
        // any single key set, but a reasonable bound for this test's fixed seed.
        int idealShare = totalKeys / 3;
        for (int count : counts.values()) {
            assertThat(count).isBetween((int) (idealShare * 0.75), (int) (idealShare * 1.25));
        }
        assertThat(counts.keySet()).containsExactlyInAnyOrder("node-1", "node-2", "node-3");
    }

    @Test
    void addingNodeOnlyRemapsAMinorityOfKeys() {
        ConsistentHashRing<String> ring = new ConsistentHashRing<>(Function.identity());
        ring.addNode("node-1");
        ring.addNode("node-2");
        ring.addNode("node-3");

        int totalKeys = 3000;
        Map<Integer, String> before = new HashMap<>();
        for (int i = 0; i < totalKeys; i++) {
            before.put(i, ring.getNode("key-" + i).orElseThrow());
        }

        ring.addNode("node-4");

        int remapped = 0;
        for (int i = 0; i < totalKeys; i++) {
            String owner = ring.getNode("key-" + i).orElseThrow();
            if (!owner.equals(before.get(i))) {
                remapped++;
            }
        }

        // Adding a 4th node to a 3-node ring should move roughly 1/4 of keys
        // (to the new node), not anywhere close to all of them — this is the
        // whole point of consistent hashing over naive hash(key) % N.
        assertThat(remapped).isLessThan(totalKeys / 2);
    }

    @Test
    void removingNodeRedistributesOnlyItsKeys() {
        ConsistentHashRing<String> ring = new ConsistentHashRing<>(Function.identity());
        ring.addNode("node-1");
        ring.addNode("node-2");
        ring.addNode("node-3");

        int totalKeys = 3000;
        Map<Integer, String> before = new HashMap<>();
        for (int i = 0; i < totalKeys; i++) {
            before.put(i, ring.getNode("key-" + i).orElseThrow());
        }

        ring.removeNode("node-2");

        for (int i = 0; i < totalKeys; i++) {
            String owner = ring.getNode("key-" + i).orElseThrow();
            String previousOwner = before.get(i);
            if (!previousOwner.equals("node-2")) {
                // keys that weren't on the removed node must not move
                assertThat(owner).isEqualTo(previousOwner);
            } else {
                assertThat(owner).isNotEqualTo("node-2");
            }
        }
    }

    @Test
    void preferenceListReturnsDistinctPhysicalNodesInRingOrder() {
        ConsistentHashRing<String> ring = new ConsistentHashRing<>(Function.identity());
        ring.addNode("node-1");
        ring.addNode("node-2");
        ring.addNode("node-3");

        List<String> preferenceList = ring.getPreferenceList("some-key", 2);

        assertThat(preferenceList).hasSize(2);
        assertThat(preferenceList).doesNotHaveDuplicates();
        assertThat(preferenceList.get(0)).isEqualTo(ring.getNode("some-key").orElseThrow());
    }

    @Test
    void preferenceListCapsAtAvailableNodeCount() {
        ConsistentHashRing<String> ring = new ConsistentHashRing<>(Function.identity());
        ring.addNode("node-1");
        ring.addNode("node-2");

        List<String> preferenceList = ring.getPreferenceList("some-key", 5);

        assertThat(preferenceList).hasSize(2);
    }
}
