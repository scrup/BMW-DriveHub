package tn.esprit.eventservice.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tn.esprit.eventservice.dto.EventLifecycleRequest;
import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.dto.EventSessionRequest;
import tn.esprit.eventservice.dto.RegistrationRequest;
import tn.esprit.eventservice.dto.RescheduleEventRequest;
import tn.esprit.eventservice.dto.SessionBookingRequest;
import tn.esprit.eventservice.dto.SessionRescheduleAdjustment;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.SessionType;
import tn.esprit.eventservice.repository.EventHistoryRepository;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.EventSessionRepository;
import tn.esprit.eventservice.repository.FavoriteRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.SessionBookingRepository;
import tn.esprit.eventservice.repository.TicketRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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
class SessionControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SessionBookingRepository sessionBookingRepository;

    @Autowired
    private EventSessionRepository eventSessionRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private RegistrationRepository registrationRepository;

    @Autowired
    private WaitingListRepository waitingListRepository;

    @Autowired
    private EventHistoryRepository eventHistoryRepository;

    @Autowired
    private FavoriteRepository favoriteRepository;

    @Autowired
    private EventRepository eventRepository;

    @AfterEach
    void cleanup() {
        sessionBookingRepository.deleteAll();
        eventSessionRepository.deleteAll();
        ticketRepository.deleteAll();
        waitingListRepository.deleteAll();
        registrationRepository.deleteAll();
        eventHistoryRepository.deleteAll();
        favoriteRepository.deleteAll();
        eventRepository.deleteAll();
    }

    private UUID createEvent(String title, int capacity, String timeRange) throws Exception {
        EventRequest request = EventRequest.builder()
                .title(title)
                .category(EventCategory.TRACK_EXPERIENCE)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.now().plusDays(15))
                .timeRange(timeRange)
                .location("Circuit du Belvédère")
                .city("Tunis")
                .capacity(capacity)
                .featuredModels(List.of("BMW M4"))
                .imageUrl("https://example.com/m4.jpg")
                .description("BMW Driving Experience")
                .build();
        MvcResult result = mockMvc.perform(post("/api/v1/events")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createSession(UUID eventId, String title, LocalTime start, LocalTime end, String location, int capacity, boolean bookingRequired) throws Exception {
        EventSessionRequest request = EventSessionRequest.builder()
                .title(title)
                .description("Detailed BMW session description")
                .type(SessionType.TEST_DRIVE)
                .startTime(start)
                .endTime(end)
                .location(location)
                .speaker("Alex Martin")
                .capacity(capacity)
                .bookingRequired(bookingRequired)
                .build();
        MvcResult result = mockMvc.perform(post("/api/v1/events/{eventId}/sessions", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private void registerUser(UUID eventId, String userId) throws Exception {
        mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest(userId))))
                .andExpect(status().isOk());
    }

    @Test
    void fullSessionCrudBookingProgramUnregisterAndSwaggerFlow() throws Exception {
        UUID eventId = createEvent("BMW M Day", 10, "09:00 – 18:00");
        UUID s1 = createSession(eventId, "M2 Track Drive", LocalTime.of(9, 0), LocalTime.of(10, 30), "Track A", 5, true);
        UUID s2 = createSession(eventId, "M4 Track Drive", LocalTime.of(10, 30), LocalTime.of(12, 0), "Track A", 5, true);
        UUID sFree = createSession(eventId, "Open Lounge", LocalTime.of(9, 30), LocalTime.of(11, 0), "VIP Lounge", 10, false);

        registerUser(eventId, "user-a");
        registerUser(eventId, "user-b");

        // Unregistered user cannot book
        mockMvc.perform(post("/api/v1/sessions/{sessionId}/book", s1)
                        .with(customer("user-unregistered"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SessionBookingRequest("user-unregistered"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_REGISTRATION_REQUIRED"));

        // Free session cannot be booked
        mockMvc.perform(post("/api/v1/sessions/{sessionId}/book", sFree)
                        .with(customer("user-a"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SessionBookingRequest("user-a"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BOOKING_NOT_REQUIRED"));

        // User-a books consecutive sessions s1 and s2
        mockMvc.perform(post("/api/v1/sessions/{sessionId}/book", s1)
                        .with(customer("user-a"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SessionBookingRequest("user-a"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookedCount").value(1))
                .andExpect(jsonPath("$.availableSpots").value(4))
                .andExpect(jsonPath("$.bookedByCurrentUser").value(true));

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/book", s2)
                        .with(customer("user-a"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SessionBookingRequest("user-a"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookedByCurrentUser").value(true));

        // Duplicate booking rejected
        mockMvc.perform(post("/api/v1/sessions/{sessionId}/book", s1)
                        .with(customer("user-a"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SessionBookingRequest("user-a"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_BOOKED"));

        // Personal program sorted by startTime and isolated per user
        mockMvc.perform(get("/api/v1/events/{eventId}/sessions/me", eventId).with(customer("user-a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].sessionTitle").value("M2 Track Drive"))
                .andExpect(jsonPath("$[1].sessionTitle").value("M4 Track Drive"));

        mockMvc.perform(get("/api/v1/session-bookings/me").with(customer("user-b")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Admin bookings list & delete protection (history exists)
        mockMvc.perform(get("/api/v1/sessions/{sessionId}/bookings", s1).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        mockMvc.perform(delete("/api/v1/sessions/{sessionId}", s1).with(admin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SESSION_HAS_BOOKINGS"));

        // Unregistering from main event cancels active session bookings
        mockMvc.perform(post("/api/v1/events/{id}/unregister", eventId)
                        .with(customer("user-a"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("user-a"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/events/{eventId}/sessions/me", eventId).with(customer("user-a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Swagger exposes session endpoints
        MvcResult apiDocsResult = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode paths = objectMapper.readTree(apiDocsResult.getResponse().getContentAsString()).get("paths");
        assertThat(paths.has("/api/v1/events/{eventId}/sessions")).isTrue();
        assertThat(paths.has("/api/v1/sessions/{sessionId}")).isTrue();
        assertThat(paths.has("/api/v1/sessions/{sessionId}/cancel")).isTrue();
        assertThat(paths.has("/api/v1/sessions/{sessionId}/bookings")).isTrue();
        assertThat(paths.has("/api/v1/sessions/{sessionId}/book")).isTrue();
        assertThat(paths.has("/api/v1/sessions/{sessionId}/unbook")).isTrue();
        assertThat(paths.has("/api/v1/events/{eventId}/sessions/me")).isTrue();
        assertThat(paths.has("/api/v1/session-bookings/me")).isTrue();
    }

    @Test
    void concurrentSessionBookingsRespectCapacity() throws Exception {
        UUID eventId = createEvent("BMW Concurrent Sessions", 10, "09:00 – 18:00");
        UUID sessionId = createSession(eventId, "Limited Slot", LocalTime.of(10, 0), LocalTime.of(11, 0), "Pad 1", 2, true);

        int threads = 5;
        for (int i = 0; i < threads; i++) {
            registerUser(eventId, "conc-user-" + i);
        }

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final String uid = "conc-user-" + i;
            Callable<Integer> task = () -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/v1/sessions/{sessionId}/book", sessionId)
                        .with(customer(uid))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(new SessionBookingRequest(uid))))
                        .andReturn().getResponse().getStatus();
            };
            futures.add(pool.submit(task));
        }

        ready.await(5, TimeUnit.SECONDS);
        start.countDown();

        int successes = 0;
        int conflicts = 0;
        for (Future<Integer> f : futures) {
            int statusCode = f.get(15, TimeUnit.SECONDS);
            if (statusCode == 200) {
                successes++;
            } else if (statusCode == 409) {
                conflicts++;
            }
        }
        pool.shutdown();

        assertThat(successes).isEqualTo(2);
        assertThat(conflicts).isEqualTo(3);
    }

    @Test
    void lifecycleCancelPostponeAndRescheduleWithSessionAdjustments() throws Exception {
        UUID eventId = createEvent("BMW Lifecycle Sessions", 10, "09:00 – 17:00");
        UUID s1 = createSession(eventId, "Afternoon Workshop", LocalTime.of(14, 0), LocalTime.of(16, 0), "Room B", 8, true);
        registerUser(eventId, "user-life");

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/book", s1)
                        .with(customer("user-life"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SessionBookingRequest("user-life"))))
                .andExpect(status().isOk());

        // Event update reducing capacity below session capacity is rejected
        EventRequest shrinkEvent = EventRequest.builder()
                .title("BMW Lifecycle Sessions")
                .category(EventCategory.TRACK_EXPERIENCE)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.now().plusDays(15))
                .timeRange("09:00 – 17:00")
                .location("Circuit du Belvédère")
                .city("Tunis")
                .capacity(5)
                .featuredModels(List.of("BMW M4"))
                .imageUrl("https://example.com/m4.jpg")
                .description("BMW Driving Experience")
                .build();
        mockMvc.perform(put("/api/v1/events/{id}", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shrinkEvent)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CAPACITY_BELOW_SESSION_CAPACITY"));

        // Postpone event -> keeps session booking, blocks new bookings
        mockMvc.perform(post("/api/v1/events/{id}/postpone", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new EventLifecycleRequest("Weather delay", "admin-1"))))
                .andExpect(status().isOk());

        registerUserCheckBlocked(s1);

        // Reschedule with incompatible hours without adjustments -> 400 listing session
        RescheduleEventRequest badReschedule = RescheduleEventRequest.builder()
                .newDate(LocalDate.now().plusDays(25))
                .newTimeRange("09:00 – 13:00")
                .reason("Shortened schedule")
                .performedBy("admin-1")
                .build();
        mockMvc.perform(post("/api/v1/events/{id}/reschedule", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badReschedule)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SESSION_SCHEDULE_INCOMPATIBLE"));

        // Reschedule with sessionAdjustments in the same transaction -> 200 OK
        RescheduleEventRequest adjustedReschedule = RescheduleEventRequest.builder()
                .newDate(LocalDate.now().plusDays(25))
                .newTimeRange("09:00 – 13:00")
                .reason("Shortened schedule with adjusted session")
                .performedBy("admin-1")
                .sessionAdjustments(List.of(
                        new SessionRescheduleAdjustment(s1, LocalTime.of(10, 0), LocalTime.of(12, 0))
                ))
                .build();
        mockMvc.perform(post("/api/v1/events/{id}/reschedule", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adjustedReschedule)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/sessions/{sessionId}", s1).with(customer("user-life")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startTime").value("10:00"))
                .andExpect(jsonPath("$.endTime").value("12:00"))
                .andExpect(jsonPath("$.bookedByCurrentUser").value(true));

        // Cancel event -> cancels session and its bookings
        mockMvc.perform(post("/api/v1/events/{id}/cancel", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new EventLifecycleRequest("Cancelled finally", "admin-1"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/sessions/{sessionId}", s1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.bookedCount").value(0));
    }

    private void registerUserCheckBlocked(UUID sessionId) throws Exception {
        mockMvc.perform(post("/api/v1/sessions/{sessionId}/book", sessionId)
                        .with(customer("user-life"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SessionBookingRequest("user-life"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_POSTPONED"));
    }
}
