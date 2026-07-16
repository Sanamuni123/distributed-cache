package com.sanamuni.cache.coordinator.dto;

import com.sanamuni.cache.coordinator.NodeInfo;

import java.util.Set;

public record RingStateResponse(Set<NodeInfo> nodes, int replicationFactor) {
}
