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
import tn.esprit.eventservice.dto.FeedbackModerationRequest;
import tn.esprit.eventservice.dto.FeedbackReplyRequest;
import tn.esprit.eventservice.dto.FeedbackRequest;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.ModerationAction;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.repository.EventFeedbackRepository;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.TicketRepository;

import java.time.Instant;
import java.time.LocalDate;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class FeedbackControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EventFeedbackRepository eventFeedbackRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private RegistrationRepository registrationRepository;

    @Autowired
    private EventRepository eventRepository;

    @AfterEach
    void cleanup() {
        eventFeedbackRepository.deleteAll();
        ticketRepository.deleteAll();
        registrationRepository.deleteAll();
        eventRepository.deleteAll();
    }

    private Event persistEvent(EventStatus status, LocalDate date) {
        return eventRepository.saveAndFlush(Event.builder()
                .title("BMW M Track Experience")
                .category(EventCategory.TRACK_EXPERIENCE)
                .status(status)
                .date(date)
                .timeRange("09:00 – 17:00")
                .location("Circuit du Belvédère")
                .city("Tunis")
                .capacity(50)
                .featuredModels(List.of("BMW M4"))
                .imageUrl("https://example.com/m4.jpg")
                .description("BMW Driving Experience")
                .build());
    }

    private Registration persistRegistrationWithTicket(Event event, String userId, boolean used) {
        Registration reg = registrationRepository.saveAndFlush(Registration.builder()
                .event(event)
                .userId(userId)
                .registeredAt(Instant.now().minusSeconds(7200))
                .status(RegistrationStatus.CONFIRMED)
                .build());
        ticketRepository.saveAndFlush(Ticket.builder()
                .registration(reg)
                .ticketCode("BMW-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                .issuedAt(Instant.now().minusSeconds(7200))
                .used(used)
                .checkInDate(used ? Instant.now().minusSeconds(3600) : null)
                .build());
        return reg;
    }

    private FeedbackRequest feedbackRequest(String userId, int overall, int org, int act, int venue, int staff, String comment) {
        return FeedbackRequest.builder()
                .userId(userId)
                .overallRating(overall)
                .organizationRating(org)
                .activitiesRating(act)
                .venueRating(venue)
                .staffRating(staff)
                .comment(comment)
                .build();
    }

    @Test
    void fullFeedbackLifecycleEligibilityModerationReplySummaryAndSwagger() throws Exception {
        Event completedEvent = persistEvent(EventStatus.COMPLETED, LocalDate.now().minusDays(2));
        Event futureEvent = persistEvent(EventStatus.REGISTRATION_OPEN, LocalDate.now().plusDays(10));

        persistRegistrationWithTicket(completedEvent, "checked-in-1", true);
        persistRegistrationWithTicket(completedEvent, "checked-in-2", true);
        persistRegistrationWithTicket(completedEvent, "no-checkin", false);
        persistRegistrationWithTicket(futureEvent, "future-user", true);

        // Eligibility checks
        mockMvc.perform(get("/api/v1/events/{eventId}/feedback/eligibility", futureEvent.getId()).with(customer("future-user")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(false))
                .andExpect(jsonPath("$.reasonCode").value("EVENT_NOT_COMPLETED"));

        mockMvc.perform(get("/api/v1/events/{eventId}/feedback/eligibility", completedEvent.getId()).with(customer("unregistered")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(false))
                .andExpect(jsonPath("$.reasonCode").value("REGISTRATION_REQUIRED"));

        mockMvc.perform(get("/api/v1/events/{eventId}/feedback/eligibility", completedEvent.getId()).with(customer("no-checkin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(false))
                .andExpect(jsonPath("$.reasonCode").value("CHECK_IN_REQUIRED"));

        mockMvc.perform(get("/api/v1/events/{eventId}/feedback/eligibility", completedEvent.getId()).with(customer("checked-in-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(true));

        // Validation: rating out of range -> 400
        mockMvc.perform(post("/api/v1/events/{eventId}/feedback", completedEvent.getId())
                        .with(customer("checked-in-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                feedbackRequest("checked-in-1", 6, 5, 5, 5, 5, "Great"))))
                .andExpect(status().isBadRequest());

        // Submit positive feedback (checked-in-1) and negative feedback (checked-in-2)
        MvcResult createRes1 = mockMvc.perform(post("/api/v1/events/{eventId}/feedback", completedEvent.getId())
                        .with(customer("checked-in-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                feedbackRequest("checked-in-1", 5, 5, 5, 4, 5, "Excellent organization and amazing track!"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sentiment").value("POSITIVE"))
                .andExpect(jsonPath("$.sentimentMethod").value("LEXICON_V1"))
                .andExpect(jsonPath("$.userId").doesNotExist())
                .andExpect(jsonPath("$.registrationId").doesNotExist())
                .andReturn();
        UUID feedbackId1 = UUID.fromString(objectMapper.readTree(createRes1.getResponse().getContentAsString()).get("id").asText());

        MvcResult createRes2 = mockMvc.perform(post("/api/v1/events/{eventId}/feedback", completedEvent.getId())
                        .with(customer("checked-in-2"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                feedbackRequest("checked-in-2", 2, 2, 3, 2, 2, "Disappointing delays and poor organization."))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sentiment").value("NEGATIVE"))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andReturn();
        UUID feedbackId2 = UUID.fromString(objectMapper.readTree(createRes2.getResponse().getContentAsString()).get("id").asText());

        // Negative feedback remains publicly visible; public summary reflects both (5+2)/2 = 3.5, 2/2 = 100% responseRate
        mockMvc.perform(get("/api/v1/events/{eventId}/feedback", completedEvent.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));

        mockMvc.perform(get("/api/v1/events/{eventId}/feedback/summary", completedEvent.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publishedCount").value(2))
                .andExpect(jsonPath("$.averageOverallRating").value(3.5))
                .andExpect(jsonPath("$.checkedInCount").value(2))
                .andExpect(jsonPath("$.responseRate").value(100.0))
                .andExpect(jsonPath("$.commentCount").value(2))
                .andExpect(jsonPath("$.sentimentCounts.POSITIVE").value(1))
                .andExpect(jsonPath("$.sentimentCounts.NEGATIVE").value(1))
                .andExpect(jsonPath("$.hiddenCount").doesNotExist());

        // Admin replies to negative feedback without altering ratings/comment
        mockMvc.perform(put("/api/v1/feedback/{feedbackId}/reply", feedbackId2)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new FeedbackReplyRequest("Thank you for your feedback, we are improving.", "admin-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overallRating").value(2))
                .andExpect(jsonPath("$.adminReply").value("Thank you for your feedback, we are improving."))
                .andExpect(jsonPath("$.repliedBy").value("admin-1"));

        // Admin hides feedbackId2 -> excluded from public list and public summary
        mockMvc.perform(patch("/api/v1/feedback/{feedbackId}/moderation", feedbackId2)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new FeedbackModerationRequest(ModerationAction.HIDE, "Contains off-topic remarks", "admin-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("HIDDEN"));

        // Client cannot bypass moderation by updating or deleting HIDDEN feedback
        mockMvc.perform(put("/api/v1/events/{eventId}/feedback/me", completedEvent.getId())
                        .with(customer("checked-in-2"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                feedbackRequest("checked-in-2", 5, 5, 5, 5, 5, "Trying to bypass"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FEEDBACK_MODERATED"));

        mockMvc.perform(delete("/api/v1/events/{eventId}/feedback/me", completedEvent.getId()).with(customer("checked-in-2")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FEEDBACK_MODERATED"));

        mockMvc.perform(get("/api/v1/events/{eventId}/feedback/summary", completedEvent.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publishedCount").value(1))
                .andExpect(jsonPath("$.averageOverallRating").value(5.0))
                .andExpect(jsonPath("$.responseRate").value(50.0));

        mockMvc.perform(get("/api/v1/events/{eventId}/feedback/admin/summary", completedEvent.getId()).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publishedCount").value(1))
                .andExpect(jsonPath("$.hiddenCount").value(1))
                .andExpect(jsonPath("$.deletedCount").value(0));

        // Restore feedbackId2
        mockMvc.perform(patch("/api/v1/feedback/{feedbackId}/moderation", feedbackId2)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new FeedbackModerationRequest(ModerationAction.RESTORE, null, "admin-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        // User1 updates, deletes, and republishes reusing the same feedback ID
        mockMvc.perform(put("/api/v1/events/{eventId}/feedback/me", completedEvent.getId())
                        .with(customer("checked-in-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                feedbackRequest("checked-in-1", 4, 4, 4, 4, 4, "Good overall"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overallRating").value(4));

        mockMvc.perform(delete("/api/v1/events/{eventId}/feedback/me", completedEvent.getId()).with(customer("checked-in-1")))
                .andExpect(status().isNoContent());

        MvcResult republishRes = mockMvc.perform(post("/api/v1/events/{eventId}/feedback", completedEvent.getId())
                        .with(customer("checked-in-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                feedbackRequest("checked-in-1", 5, 5, 5, 5, 5, "Superbe!"))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID republishedId = UUID.fromString(objectMapper.readTree(republishRes.getResponse().getContentAsString()).get("id").asText());
        assertThat(republishedId).isEqualTo(feedbackId1);

        // Personal history isolation
        mockMvc.perform(get("/api/v1/feedback/me").with(customer("checked-in-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        // Swagger documents all 12 endpoints
        MvcResult apiDocs = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();
        JsonNode paths = objectMapper.readTree(apiDocs.getResponse().getContentAsString()).get("paths");
        assertThat(paths.has("/api/v1/events/{eventId}/feedback")).isTrue();
        assertThat(paths.has("/api/v1/events/{eventId}/feedback/me")).isTrue();
        assertThat(paths.has("/api/v1/events/{eventId}/feedback/eligibility")).isTrue();
        assertThat(paths.has("/api/v1/feedback/me")).isTrue();
        assertThat(paths.has("/api/v1/events/{eventId}/feedback/summary")).isTrue();
        assertThat(paths.has("/api/v1/events/{eventId}/feedback/admin")).isTrue();
        assertThat(paths.has("/api/v1/feedback/{feedbackId}/moderation")).isTrue();
        assertThat(paths.has("/api/v1/feedback/{feedbackId}/reply")).isTrue();
        assertThat(paths.has("/api/v1/events/{eventId}/feedback/admin/summary")).isTrue();
    }

    @Test
    void concurrentDuplicateFeedbackSubmissionAllowsOnlyOne() throws Exception {
        Event completedEvent = persistEvent(EventStatus.COMPLETED, LocalDate.now().minusDays(1));
        persistRegistrationWithTicket(completedEvent, "conc-fb-user", true);

        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        String body = objectMapper.writeValueAsString(
                feedbackRequest("conc-fb-user", 5, 5, 5, 5, 5, "Excellent!")
        );

        for (int i = 0; i < threads; i++) {
            Callable<Integer> task = () -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/v1/events/{eventId}/feedback", completedEvent.getId())
                        .with(customer("conc-fb-user"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andReturn().getResponse().getStatus();
            };
            futures.add(pool.submit(task));
        }

        ready.await(5, TimeUnit.SECONDS);
        start.countDown();

        int created = 0;
        int conflicts = 0;
        for (Future<Integer> f : futures) {
            int statusCode = f.get(15, TimeUnit.SECONDS);
            if (statusCode == 201) {
                created++;
            } else if (statusCode == 409) {
                conflicts++;
            }
        }
        pool.shutdown();

        assertThat(created).isEqualTo(1);
        assertThat(conflicts).isEqualTo(3);
    }
}
