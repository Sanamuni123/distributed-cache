package com.sanamuni.cache.coordinator;

import com.sanamuni.cache.coordinator.dto.NodeRequest;
import com.sanamuni.cache.coordinator.dto.RingStateResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Cluster membership control — lets you add/remove cache-node instances at
 * runtime to demonstrate the consistent hash ring's rebalancing behavior
 * (only ~1/N of keys move on a node join/leave, not the whole keyspace).
 */
@RestController
@RequestMapping("/admin")
public class AdminController {

    private final RingManager ringManager;

    public AdminController(RingManager ringManager) {
        this.ringManager = ringManager;
    }

    @GetMapping("/ring")
    public RingStateResponse ringState() {
        return new RingStateResponse(ringManager.allNodes(), ringManager.replicationFactor());
    }

    @PostMapping("/nodes")
    public ResponseEntity<Void> join(@Valid @RequestBody NodeRequest request) {
        ringManager.join(new NodeInfo(request.id(), request.host(), request.port()));
        return ResponseEntity.status(201).build();
    }

    @DeleteMapping("/nodes/{id}")
    public ResponseEntity<Void> leave(@PathVariable String id) {
        return ringManager.leave(id)
                .map(node -> ResponseEntity.noContent().<Void>build())
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
