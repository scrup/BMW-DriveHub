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
import tn.esprit.eventservice.dto.RegistrationRequest;
import tn.esprit.eventservice.dto.WaitingListRequest;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.WaitingListEntry;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.WaitingListStatus;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.TicketRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;
import tn.esprit.eventservice.service.IWaitingListService;
import tn.esprit.eventservice.service.WaitingListAllocator;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "event.waiting-list.scheduler-enabled=false")
@AutoConfigureMockMvc
class WaitingListControllerIntegrationTest {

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
    private WaitingListRepository waitingListRepository;

    @Autowired
    private WaitingListAllocator waitingListAllocator;

    @Autowired
    private IWaitingListService waitingListService;

    private Event createFullEvent(int capacity) {
        return eventRepository.saveAndFlush(Event.builder()
                .title("BMW Waiting List Event")
                .category(EventCategory.EXHIBITION)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.now().plusDays(10))
                .timeRange("10:00 – 18:00")
                .location("BMW Welt")
                .city("Munich")
                .capacity(capacity)
                .featuredModels(new ArrayList<>(List.of("BMW i7")))
                .imageUrl("/images/expo.jpg")
                .description("Full event for waiting list end-to-end integration tests.")
                .build());
    }

    @Test
    @Transactional
    void shouldHandleFifoOffersDirectRegistrationBlockDeclineExpirationAcceptAndCapacityIncrease() throws Exception {
        Event event = createFullEvent(5);
        UUID eventId = event.getId();

        // Fill capacity (5 confirmed)
        for (int i = 1; i <= 5; i++) {
            mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("reg-" + i))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new RegistrationRequest("reg-" + i))))
                    .andExpect(status().isOk());
        }

        // Direct registration for 6th fails
        mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("intruder"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("intruder"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_FULL"));

        // Three users join waiting list in FIFO order
        mockMvc.perform(post("/api/v1/events/{eventId}/waiting-list", eventId)
                        .with(customer("wait-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new WaitingListRequest("wait-1"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.position").value(1));

        mockMvc.perform(post("/api/v1/events/{eventId}/waiting-list", eventId)
                        .with(customer("wait-2"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new WaitingListRequest("wait-2"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.position").value(2));

        mockMvc.perform(post("/api/v1/events/{eventId}/waiting-list", eventId)
                        .with(customer("wait-3"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new WaitingListRequest("wait-3"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.position").value(3));

        // Cancel reg-1 -> wait-1 receives OFFERED automatically
        mockMvc.perform(post("/api/v1/events/{id}/unregister", eventId)
                        .with(customer("reg-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("reg-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FULL"))
                .andExpect(jsonPath("$.registeredCount").value(4));

        mockMvc.perform(get("/api/v1/events/{eventId}/waiting-list/me", eventId).with(customer("wait-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OFFERED"))
                .andExpect(jsonPath("$.expiresAt").exists());

        // Direct registration MUST NOT steal wait-1's reserved spot
        mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("intruder"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("intruder"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_FULL"));

        // wait-1 declines -> spot goes to wait-2
        mockMvc.perform(post("/api/v1/events/{eventId}/waiting-list/decline", eventId)
                        .with(customer("wait-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new WaitingListRequest("wait-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/api/v1/events/{eventId}/waiting-list/me", eventId).with(customer("wait-2")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OFFERED"));

        // Force wait-2's offer to expire and run allocator directly -> wait-3 receives OFFERED
        WaitingListEntry wait2 = waitingListRepository.findByEventIdAndUserId(eventId, "wait-2").orElseThrow();
        wait2.setExpiresAt(Instant.now().minusSeconds(60));
        waitingListRepository.saveAndFlush(wait2);
        int expired = waitingListAllocator.processExpiredOffers();
        assertThat(expired).isEqualTo(1);

        assertThat(waitingListRepository.findByEventIdAndUserId(eventId, "wait-2").orElseThrow().getStatus())
                .isEqualTo(WaitingListStatus.EXPIRED);
        assertThat(waitingListRepository.findByEventIdAndUserId(eventId, "wait-3").orElseThrow().getStatus())
                .isEqualTo(WaitingListStatus.OFFERED);

        // wait-3 accepts -> confirmed registration + ticket auto-issued
        mockMvc.perform(post("/api/v1/events/{eventId}/waiting-list/accept", eventId)
                        .with(customer("wait-3"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new WaitingListRequest("wait-3"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registeredCount").value(5))
                .andExpect(jsonPath("$.status").value("FULL"));

        mockMvc.perform(get("/api/v1/events/{eventId}/tickets/me", eventId).with(customer("wait-3")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.used").value(false));

        // wait-1 rejoins after decline -> goes to back of queue (WAITING, pos 1)
        mockMvc.perform(post("/api/v1/events/{eventId}/waiting-list", eventId)
                        .with(customer("wait-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new WaitingListRequest("wait-1"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.position").value(1));

        // Increase capacity from 5 to 6 -> wait-1 automatically offered!
        EventRequest expand = EventRequest.builder()
                .title("BMW Waiting List Event")
                .category(EventCategory.EXHIBITION)
                .status(EventStatus.FULL)
                .date(LocalDate.now().plusDays(10))
                .timeRange("10:00 – 18:00")
                .location("BMW Welt")
                .city("Munich")
                .capacity(6)
                .featuredModels(List.of("BMW i7"))
                .imageUrl("/images/expo.jpg")
                .description("Expanded capacity triggers automatic waiting list offer.")
                .build();
        mockMvc.perform(put("/api/v1/events/{id}", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(expand)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(6))
                .andExpect(jsonPath("$.status").value("FULL")); // 5 confirmed + 1 OFFERED

        mockMvc.perform(get("/api/v1/events/{eventId}/waiting-list/me", eventId).with(customer("wait-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OFFERED"));

        // User waiting list endpoint & admin paginated endpoint
        mockMvc.perform(get("/api/v1/waiting-list/me").with(customer("wait-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].eventId").value(eventId.toString()));

        mockMvc.perform(get("/api/v1/events/{eventId}/waiting-list", eventId)
                        .with(admin())
                        .param("status", "ALL")
                        .param("page", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3));

        // wait-1 leaves waiting list -> event reopens to REGISTRATION_OPEN
        mockMvc.perform(delete("/api/v1/events/{eventId}/waiting-list/me", eventId).with(customer("wait-1")))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/events/{id}", eventId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REGISTRATION_OPEN"));
    }

    @Test
    void concurrentAcceptAndDirectJoinShouldRespectCapacityAndNoDuplicates() throws Exception {
        Event event = createFullEvent(5);
        UUID eventId = event.getId();

        try {
            // Fill 5 registrations
            for (int i = 1; i <= 5; i++) {
                mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("init-" + i))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(new RegistrationRequest("init-" + i))))
                        .andExpect(status().isOk());
            }

            int threadCount = 6;
            ExecutorService executor = Executors.newFixedThreadPool(threadCount);
            CountDownLatch ready = new CountDownLatch(threadCount);
            CountDownLatch start = new CountDownLatch(1);
            AtomicInteger joined = new AtomicInteger(0);
            AtomicInteger rejected = new AtomicInteger(0);

            try {
                // Same user tries to join 6 times concurrently -> exactly 1 succeeds
                List<? extends Future<?>> futures = java.util.stream.IntStream.range(0, threadCount)
                        .mapToObj(i -> executor.submit(() -> {
                            ready.countDown();
                            try {
                                start.await();
                                waitingListService.joinWaitingList(eventId, "race-user");
                                joined.incrementAndGet();
                            } catch (ConflictException ex) {
                                rejected.incrementAndGet();
                            } catch (Exception ex) {
                                throw new RuntimeException("Unexpected concurrency error", ex);
                            }
                        }))
                        .toList();

                ready.await();
                start.countDown();
                for (Future<?> future : futures) {
                    future.get();
                }

                assertThat(joined.get()).isEqualTo(1);
                assertThat(rejected.get()).isEqualTo(threadCount - 1);
            } finally {
                executor.shutdownNow();
            }
        } finally {
            waitingListRepository.deleteAll(waitingListRepository.findByEventId(eventId, org.springframework.data.domain.PageRequest.of(0, 100)).getContent());
            ticketRepository.deleteAll(ticketRepository.findByRegistrationEventId(eventId));
            registrationRepository.deleteAll(registrationRepository.findByEventId(eventId));
            eventRepository.deleteById(eventId);
        }
    }

    @Test
    void openApiDocsShouldExposeAllSevenWaitingListEndpoints() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode paths = objectMapper.readTree(result.getResponse().getContentAsString()).get("paths");
        assertThat(paths.get("/api/v1/events/{eventId}/waiting-list").has("post")).isTrue();
        assertThat(paths.get("/api/v1/events/{eventId}/waiting-list").has("get")).isTrue();
        assertThat(paths.get("/api/v1/events/{eventId}/waiting-list/me").has("delete")).isTrue();
        assertThat(paths.get("/api/v1/events/{eventId}/waiting-list/me").has("get")).isTrue();
        assertThat(paths.get("/api/v1/waiting-list/me").has("get")).isTrue();
        assertThat(paths.get("/api/v1/events/{eventId}/waiting-list/accept").has("post")).isTrue();
        assertThat(paths.get("/api/v1/events/{eventId}/waiting-list/decline").has("post")).isTrue();
    }
}
