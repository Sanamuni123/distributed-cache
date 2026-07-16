package com.sanamuni.cache.coordinator;

public class NodeUnavailableException extends RuntimeException {

    public NodeUnavailableException(String nodeId, Throwable cause) {
        super("Node " + nodeId + " did not respond", cause);
    }
}
