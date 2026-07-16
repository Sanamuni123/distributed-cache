package com.sanamuni.cache.node.dto;

public record NodeStatsResponse(String nodeId, int size, int capacity, String evictionPolicy) {
}
