package tn.esprit.eventservice.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tn.esprit.eventservice.dto.EventLifecycleRequest;
import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.dto.EventSessionRequest;
import tn.esprit.eventservice.dto.FeedbackReplyRequest;
import tn.esprit.eventservice.dto.RegistrationRequest;
import tn.esprit.eventservice.dto.SessionBookingRequest;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventFeedback;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.FeedbackStatus;
import tn.esprit.eventservice.enums.NotificationType;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.enums.SentimentType;
import tn.esprit.eventservice.enums.SessionType;
import tn.esprit.eventservice.repository.EventFeedbackRepository;
import tn.esprit.eventservice.repository.EventHistoryRepository;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.EventSessionRepository;
import tn.esprit.eventservice.repository.FavoriteRepository;
import tn.esprit.eventservice.repository.NotificationRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.SessionBookingRepository;
import tn.esprit.eventservice.repository.TicketRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;
import tn.esprit.eventservice.service.NotificationCommand;
import tn.esprit.eventservice.service.NotificationReminderScheduler;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

import static tn.esprit.eventservice.controller.EventTestTokens.admin;
import static tn.esprit.eventservice.controller.EventTestTokens.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "event.waiting-list.scheduler-enabled=false",
        "event.notifications.reminder-scheduler-enabled=false"
})
class NotificationControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationReminderScheduler reminderScheduler;

    @Autowired
    private SessionBookingRepository sessionBookingRepository;

    @Autowired
    private EventSessionRepository eventSessionRepository;

    @Autowired
    private EventFeedbackRepository eventFeedbackRepository;

    @Autowired
    private WaitingListRepository waitingListRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private RegistrationRepository registrationRepository;

    @Autowired
    private EventHistoryRepository eventHistoryRepository;

    @Autowired
    private FavoriteRepository favoriteRepository;

    @Autowired
    private EventRepository eventRepository;

    @AfterEach
    void cleanup() {
        notificationRepository.deleteAll();
        sessionBookingRepository.deleteAll();
        eventSessionRepository.deleteAll();
        eventFeedbackRepository.deleteAll();
        waitingListRepository.deleteAll();
        ticketRepository.deleteAll();
        registrationRepository.deleteAll();
        eventHistoryRepository.deleteAll();
        favoriteRepository.deleteAll();
        eventRepository.deleteAll();
    }

    @Test
    void triggersRollbackDeduplicationIsolationAndSwaggerFlow() throws Exception {
        // 1. Create UPCOMING event, favorite it, then open registrations -> FAVORITE_REGISTRATION_OPENED
        EventRequest upcomingReq = EventRequest.builder()
                .title("BMW M Preview")
                .category(EventCategory.EXHIBITION)
                .status(EventStatus.UPCOMING)
                .date(LocalDate.now().plusDays(10))
                .timeRange("09:00 – 18:00")
                .location("BMW Showroom")
                .city("Tunis")
                .capacity(5)
                .featuredModels(List.of("BMW M4"))
                .imageUrl("https://example.com/m4.jpg")
                .description("BMW M Exhibition detailed description")
                .build();
        MvcResult createRes = mockMvc.perform(post("/api/v1/events")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(upcomingReq)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID eventId = UUID.fromString(objectMapper.readTree(createRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/events/{eventId}/favorites", eventId)
                        .with(customer("fav-user"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"fav-user\"}"))
                .andExpect(status().isCreated());

        upcomingReq.setStatus(EventStatus.REGISTRATION_OPEN);
        mockMvc.perform(put("/api/v1/events/{id}", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(upcomingReq)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/notifications/me")
                        .with(customer("fav-user"))
                        .param("type", NotificationType.FAVORITE_REGISTRATION_OPENED.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        // 2. Register user-1 -> REGISTRATION_CONFIRMED + TICKET_AVAILABLE
        mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("user-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("user-1"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/notifications/me/unread-count").with(customer("user-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2));

        // 3. Duplicate registration fails & rolls back -> no new notification created
        mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("user-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("user-1"))))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/v1/notifications/me/unread-count").with(customer("user-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2));

        // 4. Book session & cancel session -> SESSION_BOOKED + SESSION_CANCELLED
        EventSessionRequest sessionReq = EventSessionRequest.builder()
                .title("M4 Briefing")
                .description("Briefing")
                .type(SessionType.WORKSHOP)
                .startTime(LocalTime.of(10, 0))
                .endTime(LocalTime.of(11, 0))
                .location("Hall 1")
                .capacity(2)
                .bookingRequired(true)
                .build();
        MvcResult sessionRes = mockMvc.perform(post("/api/v1/events/{eventId}/sessions", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sessionReq)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID sessionId = UUID.fromString(objectMapper.readTree(sessionRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/book", sessionId)
                        .with(customer("user-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SessionBookingRequest("user-1"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/cancel", sessionId).with(admin()))
                .andExpect(status().isOk());

        // 5. Cancel event -> EVENT_CANCELLED
        mockMvc.perform(post("/api/v1/events/{id}/cancel", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new EventLifecycleRequest("Cancelled for test", "admin-1"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/notifications/me")
                        .with(customer("user-1"))
                        .param("type", NotificationType.EVENT_CANCELLED.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        // 6. Ownership isolation & mark-read / delete endpoints
        MvcResult listRes = mockMvc.perform(get("/api/v1/notifications/me")
                        .with(customer("user-1"))
                        .param("read", "false"))
                .andExpect(status().isOk())
                .andReturn();
        UUID notifId = UUID.fromString(objectMapper.readTree(listRes.getResponse().getContentAsString())
                .get("items").get(0).get("id").asText());

        // Other user cannot read or delete user-1's notification
        mockMvc.perform(patch("/api/v1/notifications/{id}/read", notifId).with(customer("other-user")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_OWNERSHIP_MISMATCH"));

        mockMvc.perform(delete("/api/v1/notifications/{id}", notifId).with(customer("other-user")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_OWNERSHIP_MISMATCH"));

        // Mark one read, then mark all read, then delete read
        mockMvc.perform(patch("/api/v1/notifications/{id}/read", notifId).with(customer("user-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        mockMvc.perform(patch("/api/v1/notifications/me/read-all").with(customer("user-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));

        mockMvc.perform(delete("/api/v1/notifications/me/read").with(customer("user-1")))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/notifications/me").with(customer("user-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        // 7. Admin feedback reply trigger
        Event completedEvent = eventRepository.saveAndFlush(Event.builder()
                .title("Completed Event")
                .category(EventCategory.OPEN_DAY)
                .status(EventStatus.COMPLETED)
                .date(LocalDate.now().minusDays(1))
                .timeRange("09:00 – 17:00")
                .location("Tunis")
                .city("Tunis")
                .capacity(10)
                .featuredModels(List.of("BMW X5"))
                .imageUrl("https://example.com/x5.jpg")
                .description("Completed")
                .build());
        Registration regDone = registrationRepository.saveAndFlush(Registration.builder()
                .event(completedEvent)
                .userId("fb-user")
                .registeredAt(Instant.now().minusSeconds(7200))
                .status(RegistrationStatus.CONFIRMED)
                .build());
        ticketRepository.saveAndFlush(Ticket.builder()
                .registration(regDone)
                .ticketCode("BMW-FB-1")
                .issuedAt(Instant.now().minusSeconds(7200))
                .used(true)
                .checkInDate(Instant.now().minusSeconds(3600))
                .build());
        EventFeedback fb = eventFeedbackRepository.saveAndFlush(EventFeedback.builder()
                .registration(regDone)
                .overallRating(5)
                .organizationRating(5)
                .activitiesRating(5)
                .venueRating(5)
                .staffRating(5)
                .comment("Great!")
                .sentiment(SentimentType.POSITIVE)
                .sentimentScore(1.0)
                .sentimentMethod("LEXICON_V1")
                .status(FeedbackStatus.PUBLISHED)
                .build());

        mockMvc.perform(put("/api/v1/feedback/{feedbackId}/reply", fb.getId())
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FeedbackReplyRequest("Thank you!", "admin-1"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/notifications/me")
                        .with(customer("fb-user"))
                        .param("type", NotificationType.FEEDBACK_ADMIN_REPLY.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        // 8. Swagger exposes all 6 notification endpoints
        MvcResult apiDocs = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();
        JsonNode paths = objectMapper.readTree(apiDocs.getResponse().getContentAsString()).get("paths");
        assertThat(paths.has("/api/v1/notifications/me")).isTrue();
        assertThat(paths.has("/api/v1/notifications/me/unread-count")).isTrue();
        assertThat(paths.has("/api/v1/notifications/{id}/read")).isTrue();
        assertThat(paths.has("/api/v1/notifications/me/read-all")).isTrue();
        assertThat(paths.has("/api/v1/notifications/{id}")).isTrue();
        assertThat(paths.has("/api/v1/notifications/me/read")).isTrue();
    }

    @Test
    void reminderSchedulerGenerates24hAndFeedbackInvitationsWithDeduplication() {
        ZoneId tunis = ZoneId.of("Africa/Tunis");
        ZonedDateTime now = ZonedDateTime.now(tunis);

        // Event starting ~12h from now -> triggers 24h reminder
        ZonedDateTime in12h = now.plusHours(12);
        String timeRange12h = in12h.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))
                + " – " + in12h.plusHours(2).toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"));
        if (!in12h.plusHours(2).toLocalDate().equals(in12h.toLocalDate())) {
            timeRange12h = "10:00 – 12:00";
        }
        Event soonEvent = eventRepository.saveAndFlush(Event.builder()
                .title("Tomorrow Drive")
                .category(EventCategory.OPEN_DAY)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(in12h.toLocalDate())
                .timeRange(timeRange12h)
                .location("Showroom")
                .city("Tunis")
                .capacity(10)
                .featuredModels(List.of("BMW i5"))
                .imageUrl("https://example.com/i5.jpg")
                .description("Soon")
                .build());
        registrationRepository.saveAndFlush(Registration.builder()
                .event(soonEvent)
                .userId("rem-user")
                .registeredAt(Instant.now())
                .status(RegistrationStatus.CONFIRMED)
                .build());

        // Completed event with checked-in user without feedback -> triggers FEEDBACK_INVITATION
        Event pastEvent = eventRepository.saveAndFlush(Event.builder()
                .title("Past Drive")
                .category(EventCategory.TRACK_EXPERIENCE)
                .status(EventStatus.COMPLETED)
                .date(now.toLocalDate().minusDays(1))
                .timeRange("09:00 – 17:00")
                .location("Circuit")
                .city("Tunis")
                .capacity(10)
                .featuredModels(List.of("BMW M2"))
                .imageUrl("https://example.com/m2.jpg")
                .description("Past")
                .build());
        Registration pastReg = registrationRepository.saveAndFlush(Registration.builder()
                .event(pastEvent)
                .userId("rem-user")
                .registeredAt(Instant.now().minusSeconds(100000))
                .status(RegistrationStatus.CONFIRMED)
                .build());
        ticketRepository.saveAndFlush(Ticket.builder()
                .registration(pastReg)
                .ticketCode("BMW-REM-1")
                .issuedAt(Instant.now().minusSeconds(100000))
                .used(true)
                .checkInDate(Instant.now().minusSeconds(90000))
                .build());

        // Run scheduler twice -> deduplication prevents duplicates
        reminderScheduler.runNow();
        reminderScheduler.runNow();

        long inviteCount = notificationRepository.findAll().stream()
                .filter(n -> n.getType() == NotificationType.FEEDBACK_INVITATION)
                .count();
        assertThat(inviteCount).isEqualTo(1L);
    }
}
