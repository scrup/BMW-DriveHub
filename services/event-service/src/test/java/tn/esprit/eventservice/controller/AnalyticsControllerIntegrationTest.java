package tn.esprit.eventservice.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventFeedback;
import tn.esprit.eventservice.entity.EventSession;
import tn.esprit.eventservice.entity.Favorite;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.SessionBooking;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.entity.WaitingListEntry;
import tn.esprit.eventservice.enums.AnalyticsReportType;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.FeedbackStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.enums.SentimentType;
import tn.esprit.eventservice.enums.SessionBookingStatus;
import tn.esprit.eventservice.enums.SessionStatus;
import tn.esprit.eventservice.enums.SessionType;
import tn.esprit.eventservice.enums.WaitingListStatus;
import tn.esprit.eventservice.repository.EventFeedbackRepository;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.EventSessionRepository;
import tn.esprit.eventservice.repository.FavoriteRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.SessionBookingRepository;
import tn.esprit.eventservice.repository.TicketRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static tn.esprit.eventservice.controller.EventTestTokens.admin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AnalyticsControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    private FavoriteRepository favoriteRepository;

    @Autowired
    private EventRepository eventRepository;

    @AfterEach
    void cleanup() {
        sessionBookingRepository.deleteAll();
        eventSessionRepository.deleteAll();
        eventFeedbackRepository.deleteAll();
        waitingListRepository.deleteAll();
        ticketRepository.deleteAll();
        registrationRepository.deleteAll();
        favoriteRepository.deleteAll();
        eventRepository.deleteAll();
    }

    @Test
    void analyticsEndpointsCsvExportsAndSwaggerWorkEndToEnd() throws Exception {
        // Empty dataset check (no NaN / zero division)
        mockMvc.perform(get("/api/v1/analytics/overview").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvents").value(0))
                .andExpect(jsonPath("$.overallFillRate").value(0.0))
                .andExpect(jsonPath("$.attendanceRate").value(0.0));

        // 1. Completed event in Tunis (capacity 10, 2 confirmed regs, 1 checked-in, 1 no-show)
        Event completedEvent = eventRepository.saveAndFlush(Event.builder()
                .title("=SUM(A1:A2) BMW Track Day")
                .category(EventCategory.TRACK_EXPERIENCE)
                .status(EventStatus.COMPLETED)
                .date(LocalDate.now().minusDays(3))
                .timeRange("09:00 – 17:00")
                .location("Circuit")
                .city("Tunis")
                .capacity(10)
                .featuredModels(List.of("BMW M4"))
                .imageUrl("https://example.com/1.jpg")
                .description("Completed track event")
                .build());

        Registration reg1 = registrationRepository.saveAndFlush(Registration.builder()
                .event(completedEvent)
                .userId("secret-user-1")
                .registeredAt(Instant.now().minusSeconds(86400))
                .status(RegistrationStatus.CONFIRMED)
                .build());
        ticketRepository.saveAndFlush(Ticket.builder()
                .registration(reg1)
                .ticketCode("SECRET-CODE-1")
                .issuedAt(Instant.now().minusSeconds(86400))
                .used(true)
                .checkInDate(Instant.now().minusSeconds(80000))
                .build());

        Registration reg2 = registrationRepository.saveAndFlush(Registration.builder()
                .event(completedEvent)
                .userId("secret-user-2")
                .registeredAt(Instant.now().minusSeconds(86400))
                .status(RegistrationStatus.CONFIRMED)
                .build());
        ticketRepository.saveAndFlush(Ticket.builder()
                .registration(reg2)
                .ticketCode("SECRET-CODE-2")
                .issuedAt(Instant.now().minusSeconds(86400))
                .used(false)
                .build());

        eventFeedbackRepository.saveAndFlush(EventFeedback.builder()
                .registration(reg1)
                .overallRating(5)
                .organizationRating(5)
                .activitiesRating(5)
                .venueRating(4)
                .staffRating(5)
                .comment("Excellent!")
                .sentiment(SentimentType.POSITIVE)
                .sentimentScore(1.0)
                .sentimentMethod("LEXICON_V1")
                .status(FeedbackStatus.PUBLISHED)
                .build());

        // Hidden feedback must be excluded from satisfaction averages
        eventFeedbackRepository.saveAndFlush(EventFeedback.builder()
                .registration(reg2)
                .overallRating(1)
                .organizationRating(1)
                .activitiesRating(1)
                .venueRating(1)
                .staffRating(1)
                .comment("Hidden")
                .sentiment(SentimentType.NEGATIVE)
                .sentimentScore(-1.0)
                .sentimentMethod("LEXICON_V1")
                .status(FeedbackStatus.HIDDEN)
                .moderationReason("Spam")
                .moderatedBy("admin")
                .moderatedAt(Instant.now())
                .build());

        // 2. Open event in Sousse (capacity 20, 1 favorite, 1 session with 1 booking, 1 waiting list converted)
        Event openEvent = eventRepository.saveAndFlush(Event.builder()
                .title("BMW Open Day Sousse")
                .category(EventCategory.OPEN_DAY)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.now().plusDays(10))
                .timeRange("10:00 – 16:00")
                .location("Showroom")
                .city("Sousse")
                .capacity(20)
                .featuredModels(List.of("BMW i5"))
                .imageUrl("https://example.com/2.jpg")
                .description("Open day")
                .build());

        Registration openReg = registrationRepository.saveAndFlush(Registration.builder()
                .event(openEvent)
                .userId("secret-user-3")
                .registeredAt(Instant.now())
                .status(RegistrationStatus.CONFIRMED)
                .build());
        favoriteRepository.saveAndFlush(Favorite.builder().event(openEvent).userId("secret-user-3").build());

        EventSession session = eventSessionRepository.saveAndFlush(EventSession.builder()
                .event(openEvent)
                .title("i5 Test Drive")
                .description("Electric drive")
                .type(SessionType.TEST_DRIVE)
                .startTime(LocalTime.of(10, 30))
                .endTime(LocalTime.of(11, 30))
                .location("Track B")
                .capacity(5)
                .bookingRequired(true)
                .status(SessionStatus.SCHEDULED)
                .build());
        sessionBookingRepository.saveAndFlush(SessionBooking.builder()
                .session(session)
                .registration(openReg)
                .bookedAt(Instant.now())
                .status(SessionBookingStatus.CONFIRMED)
                .build());

        waitingListRepository.saveAndFlush(WaitingListEntry.builder()
                .event(openEvent)
                .userId("secret-user-3")
                .joinedAt(Instant.now().minusSeconds(600))
                .offeredAt(Instant.now().minusSeconds(300))
                .expiresAt(Instant.now().plusSeconds(3600))
                .status(WaitingListStatus.CONFIRMED)
                .build());

        // 3. Cancelled event (must NOT count in operationalCapacity)
        eventRepository.saveAndFlush(Event.builder()
                .title("Cancelled Event")
                .category(EventCategory.EXHIBITION)
                .status(EventStatus.CANCELLED)
                .date(LocalDate.now().plusDays(15))
                .timeRange("09:00 – 12:00")
                .location("Hall")
                .city("Tunis")
                .capacity(100)
                .featuredModels(List.of("BMW X5"))
                .imageUrl("https://example.com/3.jpg")
                .description("Cancelled")
                .build());

        // Overview: operationalCapacity = 10 + 20 = 30 (excludes 100 from cancelled), confirmed = 3 -> fillRate = 10.0%
        // Completed: 2 confirmed, 1 checkedIn -> attendanceRate = 50.0%, noShowRate = 50.0%
        // Published feedback: 1 (rating 5.0, hidden 1 excluded)
        mockMvc.perform(get("/api/v1/analytics/overview").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvents").value(3))
                .andExpect(jsonPath("$.operationalCapacity").value(30))
                .andExpect(jsonPath("$.totalConfirmedRegistrations").value(3))
                .andExpect(jsonPath("$.overallFillRate").value(10.0))
                .andExpect(jsonPath("$.checkedInCount").value(1))
                .andExpect(jsonPath("$.noShowCount").value(1))
                .andExpect(jsonPath("$.attendanceRate").value(50.0))
                .andExpect(jsonPath("$.noShowRate").value(50.0))
                .andExpect(jsonPath("$.totalFavorites").value(1))
                .andExpect(jsonPath("$.totalSessions").value(1))
                .andExpect(jsonPath("$.totalSessionBookings").value(1))
                .andExpect(jsonPath("$.publishedFeedbackCount").value(1))
                .andExpect(jsonPath("$.averageOverallRating").value(5.0));

        mockMvc.perform(get("/api/v1/analytics/events/{eventId}", completedEvent.getId()).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attendanceRate").value(50.0))
                .andExpect(jsonPath("$.averageOverallRating").value(5.0));

        mockMvc.perform(get("/api/v1/analytics/timeseries").param("granularity", "DAY").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        mockMvc.perform(get("/api/v1/analytics/categories").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        mockMvc.perform(get("/api/v1/analytics/cities").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/api/v1/analytics/waiting-list").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmedCount").value(1))
                .andExpect(jsonPath("$.conversionRate").value(100.0))
                .andExpect(jsonPath("$.averageWaitMinutes").value(5.0));

        mockMvc.perform(get("/api/v1/analytics/sessions").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSessions").value(1))
                .andExpect(jsonPath("$.confirmedBookings").value(1))
                .andExpect(jsonPath("$.overallFillRate").value(20.0));

        mockMvc.perform(get("/api/v1/analytics/feedback").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publishedCount").value(1))
                .andExpect(jsonPath("$.hiddenCount").value(1))
                .andExpect(jsonPath("$.averageOverallRating").value(5.0));

        mockMvc.perform(get("/api/v1/analytics/rankings").param("metric", "SATISFACTION").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].eventId").value(completedEvent.getId().toString()));

        // CSV Exports: UTF-8 BOM, formula-injection escaped ('=SUM...), and no personal data leaked
        for (AnalyticsReportType type : AnalyticsReportType.values()) {
            MvcResult csvResult = mockMvc.perform(get("/api/v1/analytics/export.csv")
                        .with(admin())
                            .param("reportType", type.name()))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Disposition",
                            "attachment; filename=\"bmw-events-" + type.name().toLowerCase() + ".csv\""))
                    .andReturn();
            byte[] raw = csvResult.getResponse().getContentAsByteArray();
            assertThat(raw[0]).isEqualTo((byte) 0xEF);
            assertThat(raw[1]).isEqualTo((byte) 0xBB);
            assertThat(raw[2]).isEqualTo((byte) 0xBF);
            String csvText = new String(raw, 3, raw.length - 3, StandardCharsets.UTF_8);
            assertThat(csvText).doesNotContain("secret-user-");
            assertThat(csvText).doesNotContain("SECRET-CODE-");
            if (type == AnalyticsReportType.EVENTS) {
                assertThat(csvText).contains("'=SUM(A1:A2) BMW Track Day");
            }
        }

        // Swagger exposes all 10 endpoints
        MvcResult apiDocs = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();
        JsonNode paths = objectMapper.readTree(apiDocs.getResponse().getContentAsString()).get("paths");
        assertThat(paths.has("/api/v1/analytics/overview")).isTrue();
        assertThat(paths.has("/api/v1/analytics/events/{eventId}")).isTrue();
        assertThat(paths.has("/api/v1/analytics/timeseries")).isTrue();
        assertThat(paths.has("/api/v1/analytics/categories")).isTrue();
        assertThat(paths.has("/api/v1/analytics/cities")).isTrue();
        assertThat(paths.has("/api/v1/analytics/waiting-list")).isTrue();
        assertThat(paths.has("/api/v1/analytics/sessions")).isTrue();
        assertThat(paths.has("/api/v1/analytics/feedback")).isTrue();
        assertThat(paths.has("/api/v1/analytics/rankings")).isTrue();
        assertThat(paths.has("/api/v1/analytics/export.csv")).isTrue();
    }
}
