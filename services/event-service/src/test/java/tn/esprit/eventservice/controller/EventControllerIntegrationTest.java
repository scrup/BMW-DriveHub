package tn.esprit.eventservice.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static tn.esprit.eventservice.controller.EventTestTokens.admin;
import static tn.esprit.eventservice.controller.EventTestTokens.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EventControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private RegistrationRepository registrationRepository;

    @Test
    void protectsEventActionsAndDocumentsBearerAuthentication() throws Exception {
        mockMvc.perform(post("/api/v1/events")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/events").with(customer("participant")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tickets/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/tickets/me").with(customer("participant")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/analytics/overview").with(customer("participant")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.keycloakBearer.scheme").value("bearer"))
                .andExpect(jsonPath("$.paths['/api/v1/events'].get.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/events'].post.security[0].keycloakBearer").isArray())
                .andExpect(jsonPath("$.paths['/api/v1/tickets/me'].get.responses['401']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/tickets/me'].get.parameters").doesNotExist());
    }

    @Test
    void shouldExecuteFullCrudLifecycleAgainstMariaDbWithRollback() throws Exception {
        LocalDate futureDate = LocalDate.now().plusDays(30);
        EventRequest createRequest = EventRequest.builder()
                .title("Integration Test BMW Pavilion")
                .category(EventCategory.EXHIBITION)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(futureDate)
                .timeRange("16:00 - 20:00")
                .location("BMW Welt Atrium")
                .city("Munich")
                .capacity(80)
                .featuredModels(List.of("BMW i7 xDrive60", "BMW M3 Competition"))
                .imageUrl("/images/integration.jpg")
                .description("Full HTTP integration test event rolled back after completion.")
                .build();

        MvcResult createResult = mockMvc.perform(post("/api/v1/events")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.timeRange").value("16:00 – 20:00"))
                .andExpect(jsonPath("$.registeredCount").value(0))
                .andExpect(jsonPath("$.registeredUserIds").isEmpty())
                .andReturn();

        UUID id = UUID.fromString(
                objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asText()
        );

        mockMvc.perform(get("/api/v1/events/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Integration Test BMW Pavilion"));

        mockMvc.perform(get("/api/v1/events")
                        .param("search", "munich")
                        .param("category", "ALL")
                        .param("status", "ALL")
                        .param("date", futureDate.toString())
                        .param("page", "1")
                        .param("pageSize", "9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id=='" + id + "')]").exists());

        EventRequest updateRequest = EventRequest.builder()
                .title("Integration Test Updated Event")
                .category(EventCategory.OPEN_DAY)
                .status(EventStatus.UPCOMING)
                .date(futureDate.plusDays(2))
                .timeRange("10:00 – 15:00")
                .location("Tunis Showroom")
                .city("Tunis")
                .capacity(100)
                .featuredModels(List.of("BMW i5 M60"))
                .imageUrl("/images/integration-updated.jpg")
                .description("Updated event description for integration test verification.")
                .build();

        mockMvc.perform(put("/api/v1/events/{id}", id)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Integration Test Updated Event"))
                .andExpect(jsonPath("$.category").value("OPEN_DAY"))
                .andExpect(jsonPath("$.status").value("UPCOMING"));

        mockMvc.perform(delete("/api/v1/events/{id}", id).with(admin()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/events/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EVENT_NOT_FOUND"));
    }

    @Test
    void shouldComputeEffectiveCompletedStatusAndRejectDeleteWithRegistrationHistory() throws Exception {
        Event pastEvent = eventRepository.saveAndFlush(Event.builder()
                .title("Ended Event Without Batch Update")
                .category(EventCategory.AUTOMOTIVE_MEETUP)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.now().minusDays(2))
                .timeRange("09:00 – 12:00")
                .location("Showroom")
                .city("Tunis")
                .capacity(25)
                .featuredModels(List.of("BMW M4"))
                .imageUrl("/images/past.jpg")
                .description("Past event whose stored status is still REGISTRATION_OPEN.")
                .build());

        registrationRepository.saveAndFlush(Registration.builder()
                .event(pastEvent)
                .userId("kc-history-user")
                .status(RegistrationStatus.CANCELLED)
                .build());

        mockMvc.perform(get("/api/v1/events/{id}", pastEvent.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.registeredCount").value(0));

        // Stored status in DB was NOT mutated by readOnly query
        Event reloaded = eventRepository.findById(pastEvent.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(EventStatus.REGISTRATION_OPEN);

        mockMvc.perform(get("/api/v1/events")
                        .param("search", "Ended Event Without Batch Update")
                        .param("status", "COMPLETED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(pastEvent.getId().toString()));

        mockMvc.perform(get("/api/v1/events")
                        .param("search", "Ended Event Without Batch Update")
                        .param("status", "REGISTRATION_OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        mockMvc.perform(delete("/api/v1/events/{id}", pastEvent.getId()).with(admin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_HAS_REGISTRATIONS"));
    }

    @Test
    void openApiDocsShouldExposeAllFiveEventEndpoints() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode paths = objectMapper.readTree(result.getResponse().getContentAsString()).get("paths");
        assertThat(paths.has("/api/v1/events")).isTrue();
        assertThat(paths.get("/api/v1/events").has("post")).isTrue();
        assertThat(paths.get("/api/v1/events").has("get")).isTrue();
        assertThat(paths.has("/api/v1/events/{id}")).isTrue();
        assertThat(paths.get("/api/v1/events/{id}").has("get")).isTrue();
        assertThat(paths.get("/api/v1/events/{id}").has("put")).isTrue();
        assertThat(paths.get("/api/v1/events/{id}").has("delete")).isTrue();
    }
}
