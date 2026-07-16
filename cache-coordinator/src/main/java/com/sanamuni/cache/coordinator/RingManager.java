package com.sanamuni.cache.coordinator;

import com.sanamuni.cache.hashing.ConsistentHashRing;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Owns the consistent hash ring of known cache nodes. Nodes are seeded from
 * config at startup ({@code coordinator.nodes}); {@link #join} / {@link #leave}
 * let nodes be added or removed at runtime (see AdminController), simulating
 * the scale-out / node-failure scenarios a real cluster manager would handle.
 */
@Component
public class RingManager {

    private final ConsistentHashRing<NodeInfo> ring;
    private final Map<String, NodeInfo> byId = new ConcurrentHashMap<>();

    @Value("${coordinator.replication-factor}")
    private int replicationFactor;

    @Value("${coordinator.nodes}")
    private String nodesConfig;

    public RingManager(@Value("${coordinator.virtual-nodes}") int virtualNodesPerNode) {
        this.ring = new ConsistentHashRing<>(NodeInfo::id, virtualNodesPerNode);
    }

    @PostConstruct
    void seedInitialNodes() {
        for (NodeInfo node : parse(nodesConfig)) {
            join(node);
        }
    }

    /** Parses "id=host:port,id=host:port,..." into NodeInfo instances. */
    private List<NodeInfo> parse(String config) {
        return java.util.Arrays.stream(config.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .map(entry -> {
                    String[] idAndAddress = entry.split("=", 2);
                    String id = idAndAddress[0];
                    String[] hostAndPort = idAndAddress[1].split(":", 2);
                    return new NodeInfo(id, hostAndPort[0], Integer.parseInt(hostAndPort[1]));
                })
                .toList();
    }

    public void join(NodeInfo node) {
        byId.put(node.id(), node);
        ring.addNode(node);
    }

    public Optional<NodeInfo> leave(String nodeId) {
        NodeInfo node = byId.remove(nodeId);
        if (node != null) {
            ring.removeNode(node);
        }
        return Optional.ofNullable(node);
    }

    public List<NodeInfo> preferenceList(String key) {
        return ring.getPreferenceList(key, replicationFactor);
    }

    public Set<NodeInfo> allNodes() {
        return ring.nodes();
    }

    public int replicationFactor() {
        return replicationFactor;
    }
}
