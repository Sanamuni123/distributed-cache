package com.sanamuni.cache.hashing;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Consistent hash ring with virtual nodes, used to shard cache keys across
 * physical nodes ({@code getNode}) and to pick a replica set for a key
 * ({@code getPreferenceList}).
 *
 * Why virtual nodes: with one point per physical node, adding/removing a node
 * shifts a disproportionate, unevenly-sized arc of the keyspace. Giving each
 * physical node many virtual points (default 150) spreads its share of the ring
 * into many small arcs, which (a) balances load much more evenly across nodes
 * and (b) means a node join/leave only reassigns roughly 1/N of the keyspace on
 * average, not an unpredictable chunk — the core property that makes consistent
 * hashing worth using over plain {@code hash(key) % N} (which would remap nearly
 * every key on any node count change).
 */
public class ConsistentHashRing<T> {

    private static final int DEFAULT_VIRTUAL_NODES = 150;

    private final Function<T, String> idExtractor;
    private final int virtualNodesPerNode;
    private final NavigableMap<Long, T> ring = new TreeMap<>();
    private final Map<T, Set<Long>> nodePositions = new java.util.HashMap<>();

    public ConsistentHashRing(Function<T, String> idExtractor) {
        this(idExtractor, DEFAULT_VIRTUAL_NODES);
    }

    public ConsistentHashRing(Function<T, String> idExtractor, int virtualNodesPerNode) {
        this.idExtractor = idExtractor;
        this.virtualNodesPerNode = virtualNodesPerNode;
    }

    public synchronized void addNode(T node) {
        if (nodePositions.containsKey(node)) {
            return;
        }
        Set<Long> positions = new HashSet<>();
        String id = idExtractor.apply(node);
        for (int i = 0; i < virtualNodesPerNode; i++) {
            long position = hash(id + "#" + i);
            ring.put(position, node);
            positions.add(position);
        }
        nodePositions.put(node, positions);
    }

    public synchronized void removeNode(T node) {
        Set<Long> positions = nodePositions.remove(node);
        if (positions != null) {
            positions.forEach(ring::remove);
        }
    }

    public synchronized Optional<T> getNode(String key) {
        if (ring.isEmpty()) {
            return Optional.empty();
        }
        long position = hash(key);
        Map.Entry<Long, T> entry = ring.ceilingEntry(position);
        if (entry == null) {
            entry = ring.firstEntry(); // wrap around past the highest hash back to zero
        }
        return Optional.of(entry.getValue());
    }

    /**
     * Returns up to {@code count} distinct physical nodes for {@code key}, walking
     * clockwise around the ring starting at the key's position. The first entry is
     * the primary owner (same as {@link #getNode}); the rest are replica targets.
     */
    public synchronized List<T> getPreferenceList(String key, int count) {
        if (ring.isEmpty() || count <= 0) {
            return List.of();
        }
        long position = hash(key);

        List<T> ordered = new ArrayList<>(ring.tailMap(position, true).values());
        ordered.addAll(ring.headMap(position, false).values());

        List<T> distinct = new ArrayList<>();
        Set<T> seen = new HashSet<>();
        for (T candidate : ordered) {
            if (seen.add(candidate)) {
                distinct.add(candidate);
                if (distinct.size() == count) {
                    break;
                }
            }
        }
        return distinct;
    }

    public synchronized Set<T> nodes() {
        return Set.copyOf(nodePositions.keySet());
    }

    public synchronized int nodeCount() {
        return nodePositions.size();
    }

    private long hash(String input) {
        try {
            MessageDigest md5 = MessageDigest.getInstance("MD5");
            byte[] digest = md5.digest(input.getBytes(StandardCharsets.UTF_8));
            long value = 0;
            for (int i = 0; i < 8; i++) {
                value = (value << 8) | (digest[i] & 0xffL);
            }
            return value;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 algorithm not available", e);
        }
    }
}
