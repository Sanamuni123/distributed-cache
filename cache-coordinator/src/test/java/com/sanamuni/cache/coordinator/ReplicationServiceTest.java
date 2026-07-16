package com.sanamuni.cache.coordinator;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReplicationServiceTest {

    @Mock
    private NodeHttpClient nodeHttpClient;

    private RingManager ringManager;
    private ReplicationService replicationService;

    @BeforeEach
    void setUp() {
        ringManager = new RingManager(50);
        ReflectionTestUtils.setField(ringManager, "nodesConfig",
                "node-1=localhost:9001,node-2=localhost:9002,node-3=localhost:9003");
        ReflectionTestUtils.setField(ringManager, "replicationFactor", 2);
        ringManager.seedInitialNodes();
        replicationService = new ReplicationService(ringManager, nodeHttpClient);
    }

    @Test
    void putSucceedsWhenAllReplicasAck() {
        ReplicationService.WriteResult result = replicationService.put("key1", "value1");

        assertThat(result.acknowledged()).isEqualTo(2);
        assertThat(result.targeted()).isEqualTo(2);
    }

    @Test
    void putSucceedsWithPartialAcknowledgement() {
        List<NodeInfo> targets = ringManager.preferenceList("key1");
        doThrow(new NodeUnavailableException(targets.get(0).id(), new RuntimeException("down")))
                .when(nodeHttpClient).put(eq(targets.get(0)), eq("key1"), eq("value1"));

        ReplicationService.WriteResult result = replicationService.put("key1", "value1");

        assertThat(result.acknowledged()).isEqualTo(1);
        assertThat(result.targeted()).isEqualTo(2);
    }

    @Test
    void putThrowsWhenAllReplicasFail() {
        doThrow(new NodeUnavailableException("x", new RuntimeException("down")))
                .when(nodeHttpClient).put(any(), any(), any());

        assertThatThrownBy(() -> replicationService.put("key1", "value1"))
                .isInstanceOf(NoAvailableReplicaException.class);
    }

    @Test
    void getFallsBackToNextReplicaWhenPrimaryUnavailable() {
        List<NodeInfo> targets = ringManager.preferenceList("key1");
        NodeInfo primary = targets.get(0);
        NodeInfo secondary = targets.get(1);

        when(nodeHttpClient.get(eq(primary), eq("key1")))
                .thenThrow(new NodeUnavailableException(primary.id(), new RuntimeException("down")));
        when(nodeHttpClient.get(eq(secondary), eq("key1")))
                .thenReturn(Optional.of("value1"));

        Optional<ReplicationService.ReadResult> result = replicationService.get("key1");

        assertThat(result).isPresent();
        assertThat(result.get().value()).isEqualTo("value1");
        assertThat(result.get().servedBy()).isEqualTo(secondary.id());
    }

    @Test
    void getReturnsEmptyWhenKeyGenuinelyMissing() {
        when(nodeHttpClient.get(any(), eq("missing"))).thenReturn(Optional.empty());

        assertThat(replicationService.get("missing")).isEmpty();
    }

    @Test
    void getThrowsWhenAllReplicasUnavailable() {
        when(nodeHttpClient.get(any(), any()))
                .thenThrow(new NodeUnavailableException("x", new RuntimeException("down")));

        assertThatThrownBy(() -> replicationService.get("key1"))
                .isInstanceOf(NoAvailableReplicaException.class);
    }

    @Test
    void deleteIsBestEffortAcrossReplicas() {
        List<NodeInfo> targets = ringManager.preferenceList("key1");
        doThrow(new NodeUnavailableException(targets.get(0).id(), new RuntimeException("down")))
                .when(nodeHttpClient).delete(eq(targets.get(0)), eq("key1"));

        // Should not throw even though one replica failed — delete is best-effort.
        replicationService.delete("key1");

        verify(nodeHttpClient, times(1)).delete(eq(targets.get(1)), eq("key1"));
    }
}
