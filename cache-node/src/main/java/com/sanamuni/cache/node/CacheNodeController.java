package com.sanamuni.cache.node;

import com.sanamuni.cache.core.Cache;
import com.sanamuni.cache.node.dto.CacheEntryResponse;
import com.sanamuni.cache.node.dto.NodeStatsResponse;
import com.sanamuni.cache.node.dto.PutValueRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Internal API — not meant to be called directly by end clients. The
 * cache-coordinator service is the only intended caller; it decides which
 * node(s) own a given key via consistent hashing and talks to them here.
 */
@RestController
@RequestMapping("/internal")
public class CacheNodeController {

    private final Cache<String, String> cache;

    @Value("${node.id}")
    private String nodeId;

    @Value("${cache.eviction-policy}")
    private String evictionPolicy;

    public CacheNodeController(Cache<String, String> cache) {
        this.cache = cache;
    }

    @GetMapping("/cache/{key}")
    public ResponseEntity<CacheEntryResponse> get(@PathVariable String key) {
        return cache.get(key)
                .map(value -> ResponseEntity.ok(new CacheEntryResponse(key, value, nodeId)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/cache/{key}")
    public ResponseEntity<Void> put(@PathVariable String key, @Valid @RequestBody PutValueRequest request) {
        cache.put(key, request.value());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/cache/{key}")
    public ResponseEntity<Void> delete(@PathVariable String key) {
        cache.remove(key);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/stats")
    public ResponseEntity<NodeStatsResponse> stats() {
        return ResponseEntity.ok(new NodeStatsResponse(nodeId, cache.size(), cache.capacity(), evictionPolicy));
    }
}
