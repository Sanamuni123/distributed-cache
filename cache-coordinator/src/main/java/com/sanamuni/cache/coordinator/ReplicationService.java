package com.sanamuni.cache.coordinator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Implements the replicate-writes / fail-over-reads behavior on top of the
 * ring's preference list (primary + N-1 replicas for a key).
 *
 * Write: fan out to every node in the preference list; a write "succeeds" if
 * at least one replica accepted it (availability-favoring, not a strict
 * quorum — see README for the quorum trade-off this deliberately simplifies).
 *
 * Read: try the primary first; on failure (not "not found" — actual
 * unavailability), fall through to the next replica in the list. This is what
 * lets the cluster keep serving reads for a key even if that key's primary
 * node is down, as long as at least one replica is up.
 */
@Service
public class ReplicationService {

    private static final Logger log = LoggerFactory.getLogger(ReplicationService.class);

    private final RingManager ringManager;
    private final NodeHttpClient nodeHttpClient;

    public ReplicationService(RingManager ringManager, NodeHttpClient nodeHttpClient) {
        this.ringManager = ringManager;
        this.nodeHttpClient = nodeHttpClient;
    }

    public record WriteResult(int acknowledged, int targeted) {
    }

    public record ReadResult(String value, String servedBy) {
    }

    public WriteResult put(String key, String value) {
        List<NodeInfo> targets = ringManager.preferenceList(key);
        int acknowledged = 0;
        for (NodeInfo node : targets) {
            try {
                nodeHttpClient.put(node, key, value);
                acknowledged++;
            } catch (NodeUnavailableException e) {
                log.warn("Write to {} failed for key={}: {}", node.id(), key, e.getMessage());
            }
        }
        if (acknowledged == 0) {
            throw new NoAvailableReplicaException(key);
        }
        return new WriteResult(acknowledged, targets.size());
    }

    public Optional<ReadResult> get(String key) {
        List<NodeInfo> targets = ringManager.preferenceList(key);
        boolean anyResponded = false;
        for (NodeInfo node : targets) {
            try {
                Optional<String> value = nodeHttpClient.get(node, key);
                anyResponded = true;
                if (value.isPresent()) {
                    return value.map(v -> new ReadResult(v, node.id()));
                }
                // This node responded and doesn't have the key — for a
                // consistently-replicated key that's unexpected, but we still
                // try the next replica rather than failing outright.
            } catch (NodeUnavailableException e) {
                log.warn("Read from {} failed for key={}: {}", node.id(), key, e.getMessage());
            }
        }
        if (!anyResponded) {
            throw new NoAvailableReplicaException(key);
        }
        return Optional.empty();
    }

    public void delete(String key) {
        List<NodeInfo> targets = ringManager.preferenceList(key);
        for (NodeInfo node : targets) {
            try {
                nodeHttpClient.delete(node, key);
            } catch (NodeUnavailableException e) {
                log.warn("Delete on {} failed for key={}: {}", node.id(), key, e.getMessage());
            }
        }
    }
}
