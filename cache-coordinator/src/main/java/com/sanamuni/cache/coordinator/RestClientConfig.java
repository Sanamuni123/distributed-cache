package com.sanamuni.cache.coordinator;

import org.springframework.boot.web.client.ClientHttpRequestFactories;
import org.springframework.boot.web.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class RestClientConfig {

    /**
     * Short, fixed timeouts are deliberate: a node that doesn't respond within
     * ~1s is treated as unavailable so ReplicationService can fail over to the
     * next replica quickly instead of hanging the client request.
     */
    @Bean
    public RestClient nodeRestClient() {
        ClientHttpRequestFactory factory = ClientHttpRequestFactories.get(
                ClientHttpRequestFactorySettings.DEFAULTS
                        .withConnectTimeout(Duration.ofMillis(500))
                        .withReadTimeout(Duration.ofSeconds(1)));
        return RestClient.builder().requestFactory(factory).build();
    }
}
