package com.sanamuni.cache.node.dto;

import jakarta.validation.constraints.NotNull;

public record PutValueRequest(@NotNull String value) {
}
