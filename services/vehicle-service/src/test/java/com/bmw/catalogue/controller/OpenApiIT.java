package com.bmw.catalogue.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${CATALOGUE_TEST_URL}",
        "spring.datasource.username=${CATALOGUE_TEST_USER}",
        "spring.datasource.password=${CATALOGUE_TEST_PASSWORD}"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class OpenApiIT {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired Validator validator;

    private JsonNode document() throws Exception {
        var result = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsByteArray());
    }

    @Test
    void exposesInteractiveUiAndYaml() throws Exception {
        mvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/swagger-ui/index.html"));
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("/v3/api-docs"));
        mvc.perform(get("/v3/api-docs.yaml")).andExpect(status().isOk());
    }

    @Test
    void documentsAllRoutesWithUsableExamples() throws Exception {
        var doc = document();
        mapper.writerWithDefaultPrettyPrinter().writeValue(new java.io.File("target/openapi.json"), doc);
        Set<String> ids = new HashSet<>();
        int bodies = 0;
        for (var path : doc.path("paths").properties()) {
            for (var entry : path.getValue().properties()) {
                String label = entry.getKey() + " " + path.getKey();
                var op = entry.getValue();
                assertThat(ids.add(op.path("operationId").asText())).as(label).isTrue();
                for (String text : Set.of("summary", "description")) {
                    assertThat(op.path(text).asText()).as(label + " " + text).isNotBlank();
                }
                for (var p : op.path("parameters")) {
                    String param = label + " " + p.path("name").asText();
                    assertThat(p.path("description").asText()).as(param).isNotBlank();
                    assertThat(p.hasNonNull("example")).as(param).isTrue();
                }
                if (op.has("requestBody")) {
                    bodies++;
                    var request = op.at("/requestBody/content/application~1json");
                    var ref = request.at("/schema/$ref").asText();
                    assertThat(request.hasNonNull("example")).as(label).isTrue();
                    var type = Class.forName("com.bmw.catalogue.dto.request." + ref.substring(ref.lastIndexOf('/') + 1));
                    var value = mapper.treeToValue(request.get("example"), type);
                    assertThat(validator.validate(value)).as(label).isEmpty();
                }
                var responses = op.get("responses");
                String expected = switch (entry.getKey()) {
                    case "delete" -> "204";
                    case "post" -> path.getKey().matches(".*/(vehicles|categories|dealerships|models|instances|characteristics|transfers)")
                            ? "201" : "200";
                    default -> "200";
                };
                assertThat(responses.has(expected)).as(label).isTrue();
                assertThat(responses.has("500") && responses.has("503")).as(label).isTrue();
                if (expected.equals("201")) assertThat(responses.at("/201/headers/Location").isObject()).as(label).isTrue();
                for (var response : responses.properties()) {
                    var code = response.getKey();
                    if ("204".equals(code)) {
                        assertThat(response.getValue().has("content")).isFalse();
                        continue;
                    }
                    var media = response.getValue().at("/content/application~1json");
                    assertThat(media.hasNonNull("example") && media.hasNonNull("schema")).as(label + " " + code).isTrue();
                    if (!code.startsWith("2")) {
                        assertThat(media.at("/schema/$ref").asText()).endsWith("/ApiErrorResponse");
                        assertThat(media.at("/example/status").asText()).isEqualTo(code);
                    }
                }
            }
        }
        assertThat(ids).hasSize(54);
        assertThat(bodies).isGreaterThan(15);
        assertThat(doc.at("/components/schemas/ApiErrorResponse/properties/details").isObject()).isTrue();
        assertThat(doc.at("/paths/~1api~1v1~1vehicles/get/parameters").size()).isEqualTo(15);
        assertThat(doc.at("/paths/~1api~1v1~1vehicles~1{id}/get/responses/404").isObject()).isTrue();
    }
}
