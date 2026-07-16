package com.sanamuni.cache.coordinator;

public class NoAvailableReplicaException extends RuntimeException {

    public NoAvailableReplicaException(String key) {
        super("No replica for key '" + key + "' responded");
    }
}
