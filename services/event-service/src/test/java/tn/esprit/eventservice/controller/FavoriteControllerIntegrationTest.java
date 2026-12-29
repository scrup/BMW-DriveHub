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
import tn.esprit.eventservice.dto.EventLifecycleRequest;
import tn.esprit.eventservice.dto.FavoriteRequest;
import tn.esprit.eventservice.dto.RegistrationRequest;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.FavoriteRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.TicketRepository;
import tn.esprit.eventservice.service.IFavoriteService;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "event.waiting-list.scheduler-enabled=false")
@AutoConfigureMockMvc
class FavoriteControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private EventRepository eventRepository;
    @Autowired
    private FavoriteRepository favoriteRepository;
    @Autowired
    private RegistrationRepository registrationRepository;
    @Autowired
    private TicketRepository ticketRepository;
    @Autowired
    private IFavoriteService favoriteService;

    private Event createEvent(String title, EventCategory category, EventStatus status, LocalDate date, String city) {
        return eventRepository.saveAndFlush(Event.builder()
                .title(title)
                .category(category)
                .status(status)
                .date(date)
                .timeRange("10:00 – 18:00")
                .location("BMW Showroom")
                .city(city)
                .capacity(10)
                .featuredModels(new ArrayList<>(List.of("BMW i7")))
                .imageUrl("/images/expo.jpg")
                .description("Event for favorites integration testing.")
                .build());
    }

    @Test
    @Transactional
    void shouldHandleFavoriteLifecycleIsolationFilteringPreservationAndDeletionCleanup() throws Exception {
        Event expo = createEvent("BMW Munich Expo", EventCategory.EXHIBITION, EventStatus.REGISTRATION_OPEN, LocalDate.now().plusDays(20), "Munich");
        Event meetup = createEvent("Tunis Meetup", EventCategory.AUTOMOTIVE_MEETUP, EventStatus.UPCOMING, LocalDate.now().plusDays(10), "Tunis");
        Event orphan = createEvent("Removable Event", EventCategory.OPEN_DAY, EventStatus.UPCOMING, LocalDate.now().plusDays(30), "Lyon");

        // User 1 adds expo without registering -> 201 Created, then idempotent -> 200 OK
        mockMvc.perform(post("/api/v1/events/{eventId}/favorites", expo.getId())
                        .with(customer("usr-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FavoriteRequest("usr-1"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.event.id").value(expo.getId().toString()));

        mockMvc.perform(post("/api/v1/events/{eventId}/favorites", expo.getId())
                        .with(customer("usr-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FavoriteRequest("usr-1"))))
                .andExpect(status().isOk());

        // User 1 also favorites meetup & orphan; User 2 favorites expo
        mockMvc.perform(post("/api/v1/events/{eventId}/favorites", meetup.getId())
                        .with(customer("usr-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FavoriteRequest("usr-1"))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/events/{eventId}/favorites", orphan.getId())
                        .with(customer("usr-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FavoriteRequest("usr-1"))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/events/{eventId}/favorites", expo.getId())
                        .with(customer("usr-2"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FavoriteRequest("usr-2"))))
                .andExpect(status().isCreated());

        // Count returns 2 without exposing user IDs
        mockMvc.perform(get("/api/v1/events/{eventId}/favorites/count", expo.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.userIds").doesNotExist());

        // Isolation: usr-2 only sees expo in /ids
        mockMvc.perform(get("/api/v1/favorites/me/ids").with(customer("usr-2")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0]").value(expo.getId().toString()));

        // Status check endpoint
        mockMvc.perform(get("/api/v1/events/{eventId}/favorites/me", meetup.getId()).with(customer("usr-2")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.favorited").value(false));

        // Search, filter, sort by eventDate ascending (meetup is +10d, expo is +20d)
        mockMvc.perform(get("/api/v1/favorites/me")
                        .with(customer("usr-1"))
                        .param("sortBy", "eventDate")
                        .param("page", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[0].event.id").value(meetup.getId().toString()));

        mockMvc.perform(get("/api/v1/favorites/me")
                        .with(customer("usr-1"))
                        .param("search", "munich")
                        .param("category", "EXHIBITION")
                        .param("status", "REGISTRATION_OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].event.id").value(expo.getId().toString()));

        // Register usr-1 on expo and verify removing favorite does NOT touch registration/ticket
        mockMvc.perform(post("/api/v1/events/{id}/register", expo.getId())
                        .with(customer("usr-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("usr-1"))))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/events/{eventId}/favorites/me", expo.getId()).with(customer("usr-1")))
                .andExpect(status().isNoContent());
        // Idempotent second delete
        mockMvc.perform(delete("/api/v1/events/{eventId}/favorites/me", expo.getId()).with(customer("usr-1")))
                .andExpect(status().isNoContent());

        assertThat(registrationRepository.countByEventIdAndStatus(expo.getId(), tn.esprit.eventservice.enums.RegistrationStatus.CONFIRMED))
                .isEqualTo(1L);
        assertThat(ticketRepository.findByRegistrationEventId(expo.getId())).hasSize(1);

        // Cancel meetup -> favorite preserved with CANCELLED status
        mockMvc.perform(post("/api/v1/events/{eventId}/cancel", meetup.getId())
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new EventLifecycleRequest("Cancelled meetup", "admin-1"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/favorites/me")
                        .with(customer("usr-1"))
                        .param("status", "CANCELLED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].event.id").value(meetup.getId().toString()));

        // Physical delete of orphan removes its favorite automatically in same transaction
        mockMvc.perform(delete("/api/v1/events/{id}", orphan.getId()).with(admin()))
                .andExpect(status().isNoContent());
        assertThat(favoriteRepository.countByEventId(orphan.getId())).isZero();
    }

    @Test
    void concurrentFavoriteAddsShouldCreateExactlyOneRecord() throws Exception {
        Event event = createEvent("Concurrent Fav Event", EventCategory.OPEN_DAY, EventStatus.UPCOMING, LocalDate.now().plusDays(15), "Paris");
        UUID eventId = event.getId();
        int threads = 6;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger createdCount = new AtomicInteger(0);
        AtomicInteger idempotentCount = new AtomicInteger(0);

        try {
            List<? extends Future<?>> futures = java.util.stream.IntStream.range(0, threads)
                    .mapToObj(i -> executor.submit(() -> {
                        ready.countDown();
                        try {
                            start.await();
                            if (favoriteService.addFavorite(eventId, "same-fav-user").created()) {
                                createdCount.incrementAndGet();
                            } else {
                                idempotentCount.incrementAndGet();
                            }
                        } catch (Exception ex) {
                            throw new RuntimeException("Unexpected concurrency error in favorites", ex);
                        }
                    }))
                    .toList();

            ready.await();
            start.countDown();
            for (Future<?> f : futures) {
                f.get();
            }

            assertThat(createdCount.get()).isEqualTo(1);
            assertThat(idempotentCount.get()).isEqualTo(threads - 1);
            assertThat(favoriteRepository.countByEventId(eventId)).isEqualTo(1L);
        } finally {
            executor.shutdownNow();
            favoriteRepository.findByEventIdAndUserId(eventId, "same-fav-user")
                    .ifPresent(favoriteRepository::delete);
            eventRepository.deleteById(eventId);
        }
    }

    @Test
    void openApiDocsShouldExposeAllSixFavoriteEndpoints() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode paths = objectMapper.readTree(result.getResponse().getContentAsString()).get("paths");
        assertThat(paths.get("/api/v1/events/{eventId}/favorites").has("post")).isTrue();
        assertThat(paths.get("/api/v1/events/{eventId}/favorites/me").has("delete")).isTrue();
        assertThat(paths.get("/api/v1/events/{eventId}/favorites/me").has("get")).isTrue();
        assertThat(paths.get("/api/v1/events/{eventId}/favorites/count").has("get")).isTrue();
        assertThat(paths.get("/api/v1/favorites/me").has("get")).isTrue();
        assertThat(paths.get("/api/v1/favorites/me/ids").has("get")).isTrue();
    }
}
