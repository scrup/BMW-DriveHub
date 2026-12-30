package com.bmw.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EurekaServerApplicationTests {
    @Test
    void servesDashboardAndRegistry(@LocalServerPort int port) {
        var client = new TestRestTemplate();
        var base = "http://127.0.0.1:" + port;
        assertThat(client.getForObject(base + "/", String.class)).contains("Eureka");
        var registry = client.getForObject(base + "/eureka/apps", JsonNode.class);
        assertThat(registry.path("applications").path("application").isArray()).isTrue();
    }
}
