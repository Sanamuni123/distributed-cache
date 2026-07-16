package com.sanamuni.cache.coordinator;

import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;
import java.util.Optional;

/**
 * Thin wrapper around calls to a single cache-node's internal REST API.
 * Any transport-level failure (timeout, connection refused, 5xx) is surfaced
 * as {@link NodeUnavailableException} so callers (ReplicationService) can
 * decide how to fail over — a 404 ("key not found") is a normal, successful
 * response and is NOT treated as unavailability.
 */
@Component
public class NodeHttpClient {

    private final RestClient restClient;

    public NodeHttpClient(RestClient nodeRestClient) {
        this.restClient = nodeRestClient;
    }

    public Optional<String> get(NodeInfo node, String key) {
        try {
            Map<String, Object> body = restClient.get()
                    .uri(node.baseUrl() + "/internal/cache/{key}", key)
                    .retrieve()
                    .body(Map.class);
            return Optional.ofNullable(body).map(b -> (String) b.get("value"));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            throw new NodeUnavailableException(node.id(), e);
        }
    }

    public void put(NodeInfo node, String key, String value) {
        try {
            restClient.put()
                    .uri(node.baseUrl() + "/internal/cache/{key}", key)
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .body(Map.of("value", value))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw new NodeUnavailableException(node.id(), e);
        }
    }

    public void delete(NodeInfo node, String key) {
        try {
            restClient.delete()
                    .uri(node.baseUrl() + "/internal/cache/{key}", key)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw new NodeUnavailableException(node.id(), e);
        }
    }
}
