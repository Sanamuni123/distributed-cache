package com.sanamuni.cache.core;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Least-Recently-Used cache, O(1) get/put, built from a HashMap + a hand-rolled
 * doubly linked list (intentionally not {@link java.util.LinkedHashMap} — the point
 * of this class is to demonstrate the underlying technique, LeetCode-146-style).
 *
 * The list is kept ordered most-recently-used at the head, least-recently-used at
 * the tail; eviction always removes the tail.
 *
 * Thread safety: guarded by a single {@link ReentrantLock} (coarse-grained). A
 * production cache (e.g. Caffeine) would use striped/segmented locking or a
 * lock-free ring buffer for higher concurrency — documented as a known trade-off
 * in the README rather than implemented here, since it adds significant
 * complexity for a single-node building block whose real scalability comes from
 * sharding across many nodes (see ConsistentHashRing), not from squeezing more
 * throughput out of one node's lock.
 */
public class LruCache<K, V> implements Cache<K, V> {

    private static final class Node<K, V> {
        K key;
        V value;
        Node<K, V> prev;
        Node<K, V> next;

        Node(K key, V value) {
            this.key = key;
            this.value = value;
        }
    }

    private final int capacity;
    private final Map<K, Node<K, V>> index = new HashMap<>();
    private final ReentrantLock lock = new ReentrantLock();

    // Sentinel head/tail nodes avoid null-checks at the list boundaries.
    private final Node<K, V> head = new Node<>(null, null);
    private final Node<K, V> tail = new Node<>(null, null);

    public LruCache(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        this.capacity = capacity;
        head.next = tail;
        tail.prev = head;
    }

    @Override
    public Optional<V> get(K key) {
        lock.lock();
        try {
            Node<K, V> node = index.get(key);
            if (node == null) {
                return Optional.empty();
            }
            moveToHead(node);
            return Optional.of(node.value);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void put(K key, V value) {
        lock.lock();
        try {
            Node<K, V> existing = index.get(key);
            if (existing != null) {
                existing.value = value;
                moveToHead(existing);
                return;
            }

            if (index.size() >= capacity) {
                evictTail();
            }

            Node<K, V> node = new Node<>(key, value);
            index.put(key, node);
            insertAfterHead(node);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void remove(K key) {
        lock.lock();
        try {
            Node<K, V> node = index.remove(key);
            if (node != null) {
                unlink(node);
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public int size() {
        lock.lock();
        try {
            return index.size();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public int capacity() {
        return capacity;
    }

    private void evictTail() {
        Node<K, V> lru = tail.prev;
        if (lru == head) {
            return;
        }
        unlink(lru);
        index.remove(lru.key);
    }

    private void moveToHead(Node<K, V> node) {
        unlink(node);
        insertAfterHead(node);
    }

    private void insertAfterHead(Node<K, V> node) {
        node.prev = head;
        node.next = head.next;
        head.next.prev = node;
        head.next = node;
    }

    private void unlink(Node<K, V> node) {
        node.prev.next = node.next;
        node.next.prev = node.prev;
    }
}
