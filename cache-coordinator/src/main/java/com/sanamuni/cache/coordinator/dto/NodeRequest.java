package com.sanamuni.cache.coordinator.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record NodeRequest(@NotBlank String id, @NotBlank String host, @NotNull Integer port) {
}
