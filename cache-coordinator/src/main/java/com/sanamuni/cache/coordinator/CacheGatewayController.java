package com.sanamuni.cache.coordinator;

import com.sanamuni.cache.coordinator.dto.GetValueResponse;
import com.sanamuni.cache.coordinator.dto.PutValueRequest;
import com.sanamuni.cache.coordinator.dto.PutValueResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Public entry point. Callers never talk to cache-node instances directly —
 * the coordinator resolves each key to its owning node(s) via the consistent
 * hash ring and handles replication/fail-over transparently.
 */
@RestController
@RequestMapping("/api/v1/cache")
public class CacheGatewayController {

    private final ReplicationService replicationService;

    public CacheGatewayController(ReplicationService replicationService) {
        this.replicationService = replicationService;
    }

    @GetMapping("/{key}")
    public ResponseEntity<GetValueResponse> get(@PathVariable String key) {
        return replicationService.get(key)
                .map(result -> ResponseEntity.ok(new GetValueResponse(key, result.value(), result.servedBy())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/{key}")
    public ResponseEntity<PutValueResponse> put(@PathVariable String key, @Valid @RequestBody PutValueRequest request) {
        ReplicationService.WriteResult result = replicationService.put(key, request.value());
        return ResponseEntity.ok(new PutValueResponse(key, result.acknowledged(), result.targeted()));
    }

    @DeleteMapping("/{key}")
    public ResponseEntity<Void> delete(@PathVariable String key) {
        replicationService.delete(key);
        return ResponseEntity.noContent().build();
    }
}
