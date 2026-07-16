package com.sanamuni.cache.coordinator.dto;

public record PutValueResponse(String key, int replicatedTo, int replicationFactor) {
}
