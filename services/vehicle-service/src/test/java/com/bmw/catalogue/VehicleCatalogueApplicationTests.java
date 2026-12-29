package com.bmw.catalogue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("bootstrap")
class VehicleCatalogueApplicationTests {

    @Test
    void publishesOpenApiDocument(@Autowired TestRestTemplate client) {
        var response = client.getForEntity("http://127.0.0.1:" + port + "/v3/api-docs",
                JsonNode.class);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody().path("openapi").asText()).startsWith("3.");
    }

    @LocalServerPort
    private int port;
}
