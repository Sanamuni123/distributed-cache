package com.sanamuni.cache.coordinator.dto;

import jakarta.validation.constraints.NotBlank;

public record PutValueRequest(@NotBlank String value) {
}
