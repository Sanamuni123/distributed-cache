package com.sanamuni.cache.coordinator.dto;

public record GetValueResponse(String key, String value, String servedBy) {
}
