package com.sanamuni.cache.node;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sanamuni.cache.core.Cache;
import com.sanamuni.cache.core.CacheFactory;
import com.sanamuni.cache.core.EvictionPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CacheNodeController.class)
@org.springframework.test.context.TestPropertySource(properties = {
        "node.id=test-node",
        "cache.eviction-policy=LRU"
})
@org.springframework.context.annotation.Import(CacheNodeControllerTest.TestConfig.class)
class CacheNodeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @TestConfiguration
    static class TestConfig {
        @Bean
        public Cache<String, String> cache() {
            return CacheFactory.create(EvictionPolicy.LRU, 10);
        }
    }

    @Test
    void getMissingKeyReturns404() throws Exception {
        mockMvc.perform(get("/internal/cache/missing"))
                .andExpect(status().isNotFound());
    }

    @Test
    void putThenGetRoundTrips() throws Exception {
        mockMvc.perform(put("/internal/cache/foo")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new PutBody("bar"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/internal/cache/foo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.key").value("foo"))
                .andExpect(jsonPath("$.value").value("bar"))
                .andExpect(jsonPath("$.nodeId").value("test-node"));
    }

    @Test
    void deleteRemovesKey() throws Exception {
        mockMvc.perform(put("/internal/cache/foo")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new PutBody("bar"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/internal/cache/foo"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/internal/cache/foo"))
                .andExpect(status().isNotFound());
    }

    @Test
    void statsReflectsSizeAndCapacity() throws Exception {
        mockMvc.perform(put("/internal/cache/a")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new PutBody("1"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/internal/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId").value("test-node"))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.capacity").value(10));
    }

    private record PutBody(String value) {
    }
}
