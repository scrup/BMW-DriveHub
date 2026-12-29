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
import tn.esprit.eventservice.dto.RegistrationRequest;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.TicketRepository;
import tn.esprit.eventservice.service.IRegistrationService;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static tn.esprit.eventservice.controller.EventTestTokens.admin;
import static tn.esprit.eventservice.controller.EventTestTokens.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RegistrationControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private RegistrationRepository registrationRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private IRegistrationService registrationService;

    private Event createFutureOpenEvent(int capacity) {
        return eventRepository.saveAndFlush(Event.builder()
                .title("Registration Integration Event")
                .category(EventCategory.TRACK_EXPERIENCE)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.now().plusDays(15))
                .timeRange("09:00 – 17:00")
                .location("Salzburgring")
                .city("Salzburg")
                .capacity(capacity)
                .featuredModels(new ArrayList<>(List.of("BMW M3 Competition")))
                .imageUrl("/images/track.jpg")
                .description("Future event for registration integration and concurrency tests.")
                .build());
    }

    @Test
    @Transactional
    void shouldHandleRegisterCancelReactivateFullReopenAndListingWorkflow() throws Exception {
        Event event = createFutureOpenEvent(2);
        UUID eventId = event.getId();

        // First registration
        mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("usr-alpha"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("usr-alpha"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(eventId.toString()))
                .andExpect(jsonPath("$.status").value("REGISTRATION_OPEN"))
                .andExpect(jsonPath("$.registeredCount").value(1))
                .andExpect(jsonPath("$.registeredUserIds[0]").value("usr-alpha"));

        // Duplicate rejected
        mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("usr-alpha"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("usr-alpha"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_REGISTERED"));

        // Second registration fills capacity -> FULL
        mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("usr-beta"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("usr-beta"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FULL"))
                .andExpect(jsonPath("$.registeredCount").value(2))
                .andExpect(jsonPath("$.registeredUserIds[0]").value("usr-beta"));

        // Third registration rejected as FULL
        mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("usr-gamma"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("usr-gamma"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_FULL"));

        // Public GET /events/{id} must not expose other users' IDs
        mockMvc.perform(get("/api/v1/events/{id}", eventId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FULL"))
                .andExpect(jsonPath("$.registeredCount").value(2))
                .andExpect(jsonPath("$.registeredUserIds").isEmpty());

        // Capture initial registration ID and timestamp for reactivation check
        Registration alphaBefore = registrationRepository.findByEventIdAndUserId(eventId, "usr-alpha").orElseThrow();
        UUID alphaRegId = alphaBefore.getId();
        Instant alphaInitialTime = Instant.parse("2026-01-01T00:00:00Z");
        alphaBefore.setRegisteredAt(alphaInitialTime);
        registrationRepository.saveAndFlush(alphaBefore);

        // Cancel usr-alpha -> history preserved, event reopened to REGISTRATION_OPEN
        mockMvc.perform(post("/api/v1/events/{id}/unregister", eventId)
                        .with(customer("usr-alpha"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("usr-alpha"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REGISTRATION_OPEN"))
                .andExpect(jsonPath("$.registeredCount").value(1))
                .andExpect(jsonPath("$.registeredUserIds").isEmpty());

        // Filtered participant listings
        mockMvc.perform(get("/api/v1/events/{id}/registrations", eventId)
                        .with(admin())
                        .param("status", "CANCELLED")
                        .param("page", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].userId").value("usr-alpha"));

        mockMvc.perform(get("/api/v1/events/{id}/registrations", eventId)
                        .with(admin())
                        .param("status", "ALL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));

        mockMvc.perform(get("/api/v1/events/{id}/registrations", eventId)
                        .with(admin())
                        .param("status", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        // User history endpoint /me
        mockMvc.perform(get("/api/v1/registrations/me").with(customer("usr-alpha"))
                        .param("userId", "usr-beta"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].eventId").value(eventId.toString()))
                .andExpect(jsonPath("$[0].status").value("CANCELLED"));

        // Reactivate usr-alpha -> reuses same row, updates registeredAt, refills to FULL
        mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("usr-alpha"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("usr-alpha"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FULL"))
                .andExpect(jsonPath("$.registeredCount").value(2));

        List<Registration> allRegs = registrationRepository.findByEventId(eventId);
        assertThat(allRegs).hasSize(2);
        Registration alphaAfter = registrationRepository.findByEventIdAndUserId(eventId, "usr-alpha").orElseThrow();
        assertThat(alphaAfter.getId()).isEqualTo(alphaRegId);
        assertThat(alphaAfter.getStatus()).isEqualTo(RegistrationStatus.CONFIRMED);
        assertThat(alphaAfter.getRegisteredAt()).isAfter(alphaInitialTime);
    }

    @Test
    void concurrentRegistrationsShouldNeverExceedCapacity() throws Exception {
        Event event = createFutureOpenEvent(5);
        UUID eventId = event.getId();
        int threadCount = 10;

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger(0);
        AtomicInteger conflicts = new AtomicInteger(0);

        try {
            List<? extends Future<?>> futures = java.util.stream.IntStream.range(0, threadCount)
                    .mapToObj(i -> executor.submit(() -> {
                        ready.countDown();
                        try {
                            start.await();
                            registrationService.register(eventId, "concurrent-user-" + i);
                            succeeded.incrementAndGet();
                        } catch (ConflictException ex) {
                            conflicts.incrementAndGet();
                        } catch (Exception ex) {
                            throw new RuntimeException("Unexpected exception during concurrent registration", ex);
                        }
                    }))
                    .toList();

            ready.await();
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }

            assertThat(succeeded.get()).isEqualTo(5);
            assertThat(conflicts.get()).isEqualTo(5);
            assertThat(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED))
                    .isEqualTo(5L);
            assertThat(eventRepository.findById(eventId).orElseThrow().getStatus())
                    .isEqualTo(EventStatus.FULL);
        } finally {
            executor.shutdownNow();
            // Manual cleanup because concurrent threads commit separate DB transactions.
            ticketRepository.deleteAll(ticketRepository.findByRegistrationEventId(eventId));
            registrationRepository.deleteAll(registrationRepository.findByEventId(eventId));
            eventRepository.deleteById(eventId);
        }
    }

    @Test
    void openApiDocsShouldExposeAllFourRegistrationEndpoints() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode paths = objectMapper.readTree(result.getResponse().getContentAsString()).get("paths");
        assertThat(paths.get("/api/v1/events/{id}/register").has("post")).isTrue();
        assertThat(paths.get("/api/v1/events/{id}/unregister").has("post")).isTrue();
        assertThat(paths.get("/api/v1/events/{id}/registrations").has("get")).isTrue();
        assertThat(paths.get("/api/v1/registrations/me").has("get")).isTrue();
    }
}
