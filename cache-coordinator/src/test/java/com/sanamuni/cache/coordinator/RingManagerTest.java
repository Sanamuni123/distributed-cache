package com.sanamuni.cache.coordinator;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class RingManagerTest {

    private RingManager ringManager;

    @BeforeEach
    void setUp() {
        ringManager = new RingManager(50);
        ReflectionTestUtils.setField(ringManager, "nodesConfig",
                "node-1=localhost:9001,node-2=localhost:9002,node-3=localhost:9003");
        ReflectionTestUtils.setField(ringManager, "replicationFactor", 2);
        ringManager.seedInitialNodes();
    }

    @Test
    void seedsAllConfiguredNodes() {
        assertThat(ringManager.allNodes()).hasSize(3);
    }

    @Test
    void preferenceListSizeMatchesReplicationFactor() {
        List<NodeInfo> preferenceList = ringManager.preferenceList("some-key");
        assertThat(preferenceList).hasSize(2);
        assertThat(preferenceList).doesNotHaveDuplicates();
    }

    @Test
    void joinAddsNodeToRing() {
        ringManager.join(new NodeInfo("node-4", "localhost", 9004));
        assertThat(ringManager.allNodes()).hasSize(4);
    }

    @Test
    void leaveRemovesNodeById() {
        Optional<NodeInfo> removed = ringManager.leave("node-2");
        assertThat(removed).isPresent();
        assertThat(removed.get().id()).isEqualTo("node-2");
        assertThat(ringManager.allNodes()).hasSize(2);
        assertThat(ringManager.allNodes()).noneMatch(n -> n.id().equals("node-2"));
    }

    @Test
    void leaveUnknownIdIsNoOp() {
        Optional<NodeInfo> removed = ringManager.leave("does-not-exist");
        assertThat(removed).isEmpty();
        assertThat(ringManager.allNodes()).hasSize(3);
    }
}
