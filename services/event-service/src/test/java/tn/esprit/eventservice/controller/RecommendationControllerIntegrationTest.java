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
import tn.esprit.eventservice.entity.Favorite;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.entity.WaitingListEntry;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.FeedbackStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.enums.SentimentType;
import tn.esprit.eventservice.enums.WaitingListStatus;
import tn.esprit.eventservice.repository.EventFeedbackRepository;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.FavoriteRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.TicketRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static tn.esprit.eventservice.controller.EventTestTokens.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RecommendationControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
        eventFeedbackRepository.deleteAll();
        waitingListRepository.deleteAll();
        ticketRepository.deleteAll();
        registrationRepository.deleteAll();
        favoriteRepository.deleteAll();
        eventRepository.deleteAll();
    }

    private Event persistEvent(
            String title,
            EventCategory category,
            EventStatus status,
            LocalDate date,
            String city,
            int capacity,
            List<String> models
    ) {
        return eventRepository.saveAndFlush(Event.builder()
                .title(title)
                .category(category)
                .status(status)
                .date(date)
                .timeRange("09:00 – 17:00")
                .location("BMW Arena")
                .city(city)
                .capacity(capacity)
                .featuredModels(models)
                .imageUrl("https://example.com/bmw.jpg")
                .description("BMW Event")
                .build());
    }

    @Test
    void personalizedRecommendationsColdStartExclusionsSimilarTrendingAndSwagger() throws Exception {
        LocalDate future10 = LocalDate.now().plusDays(10);
        LocalDate future20 = LocalDate.now().plusDays(20);
        LocalDate past5 = LocalDate.now().minusDays(5);

        // Past attended event (positive feedback) -> builds strong TRACK_EXPERIENCE + M4 + Tunis preference
        Event pastTrack = persistEvent("Past M Track", EventCategory.TRACK_EXPERIENCE, EventStatus.COMPLETED,
                past5, "Tunis", 20, List.of("BMW M4", "BMW M2"));
        Registration attendedReg = registrationRepository.saveAndFlush(Registration.builder()
                .event(pastTrack)
                .userId("driver-1")
                .registeredAt(Instant.now().minusSeconds(10000))
                .status(RegistrationStatus.CONFIRMED)
                .build());
        ticketRepository.saveAndFlush(Ticket.builder()
                .registration(attendedReg)
                .ticketCode("BMW-PAST-1")
                .issuedAt(Instant.now().minusSeconds(10000))
                .used(true)
                .checkInDate(Instant.now().minusSeconds(9000))
                .build());
        eventFeedbackRepository.saveAndFlush(EventFeedback.builder()
                .registration(attendedReg)
                .overallRating(5)
                .organizationRating(5)
                .activitiesRating(5)
                .venueRating(5)
                .staffRating(5)
                .comment("Excellent!")
                .sentiment(SentimentType.POSITIVE)
                .sentimentScore(1.0)
                .sentimentMethod("LEXICON_V1")
                .status(FeedbackStatus.PUBLISHED)
                .build());

        // Past disliked event -> reduces OPEN_DAY affinity
        Event pastOpenDay = persistEvent("Past Open Day", EventCategory.OPEN_DAY, EventStatus.COMPLETED,
                past5.minusDays(2), "Sfax", 20, List.of("BMW X1"));
        Registration dislikedReg = registrationRepository.saveAndFlush(Registration.builder()
                .event(pastOpenDay)
                .userId("driver-1")
                .registeredAt(Instant.now().minusSeconds(12000))
                .status(RegistrationStatus.CONFIRMED)
                .build());
        ticketRepository.saveAndFlush(Ticket.builder()
                .registration(dislikedReg)
                .ticketCode("BMW-PAST-2")
                .issuedAt(Instant.now().minusSeconds(12000))
                .used(true)
                .checkInDate(Instant.now().minusSeconds(11000))
                .build());
        eventFeedbackRepository.saveAndFlush(EventFeedback.builder()
                .registration(dislikedReg)
                .overallRating(1)
                .organizationRating(1)
                .activitiesRating(2)
                .venueRating(2)
                .staffRating(1)
                .comment("Disappointing.")
                .sentiment(SentimentType.NEGATIVE)
                .sentimentScore(-1.0)
                .sentimentMethod("LEXICON_V1")
                .status(FeedbackStatus.PUBLISHED)
                .build());

        // Candidate 1: Ideal match (TRACK_EXPERIENCE, BMW M4 & M2, Tunis, favorited by user)
        Event idealMatch = persistEvent("Future M4 Track", EventCategory.TRACK_EXPERIENCE, EventStatus.REGISTRATION_OPEN,
                future10, "Tunis", 15, List.of("bmw m4", "bmw m2"));
        favoriteRepository.saveAndFlush(Favorite.builder().event(idealMatch).userId("driver-1").build());

        // Candidate 2: Different category & disliked
        Event openDayCandidate = persistEvent("Future Open Day", EventCategory.OPEN_DAY, EventStatus.UPCOMING,
                future20, "Sousse", 30, List.of("BMW iX1"));

        // Excluded candidates:
        // a) Already registered
        Event alreadyRegistered = persistEvent("Already Registered Event", EventCategory.TRACK_EXPERIENCE, EventStatus.REGISTRATION_OPEN,
                future10.plusDays(1), "Tunis", 20, List.of("BMW M4"));
        registrationRepository.saveAndFlush(Registration.builder()
                .event(alreadyRegistered)
                .userId("driver-1")
                .registeredAt(Instant.now())
                .status(RegistrationStatus.CONFIRMED)
                .build());

        // b) Cancelled, Postponed, Full
        persistEvent("Cancelled Event", EventCategory.TRACK_EXPERIENCE, EventStatus.CANCELLED,
                future10, "Tunis", 20, List.of("BMW M4"));
        persistEvent("Postponed Event", EventCategory.TRACK_EXPERIENCE, EventStatus.POSTPONED,
                future10, "Tunis", 20, List.of("BMW M4"));
        persistEvent("Full Event", EventCategory.TRACK_EXPERIENCE, EventStatus.FULL,
                future10, "Tunis", 20, List.of("BMW M4"));

        // c) Reserved full by active waiting list offer (capacity 1, 1 active OFFERED)
        Event waitingReservedFull = persistEvent("Reserved Full Event", EventCategory.TRACK_EXPERIENCE, EventStatus.REGISTRATION_OPEN,
                future10, "Tunis", 1, List.of("BMW M4"));
        waitingListRepository.saveAndFlush(WaitingListEntry.builder()
                .event(waitingReservedFull)
                .userId("other-user")
                .joinedAt(Instant.now().minusSeconds(300))
                .status(WaitingListStatus.OFFERED)
                .offeredAt(Instant.now().minusSeconds(60))
                .expiresAt(Instant.now().plusSeconds(3600))
                .build());

        // 1. Personalized recommendations -> idealMatch first, openDayCandidate second, all excluded absent
        mockMvc.perform(get("/api/v1/events/recommendations")
                        .with(customer("driver-1"))
                        .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].event.id").value(idealMatch.getId().toString()))
                .andExpect(jsonPath("$[0].personalized").value(true))
                .andExpect(jsonPath("$[0].reasons[0].code").isNotEmpty())
                .andExpect(jsonPath("$[1].event.id").value(openDayCandidate.getId().toString()));

        // 2. Preference profile isolation & negative feedback tracking
        mockMvc.perform(get("/api/v1/recommendations/preferences/me").with(customer("driver-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personalized").value(true))
                .andExpect(jsonPath("$.attendedEventCount").value(2))
                .andExpect(jsonPath("$.dislikedCategories[0]").value("OPEN_DAY"));

        // 3. Cold start user -> personalized=false
        mockMvc.perform(get("/api/v1/events/recommendations")
                        .with(customer("brand-new-user"))
                        .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].personalized").value(false));

        // 4. Similar events -> idealMatch is more similar to pastTrack than openDayCandidate
        mockMvc.perform(get("/api/v1/events/{eventId}/similar", pastTrack.getId())
                        .param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].event.id").value(idealMatch.getId().toString()));

        // 5. Trending events & limit validation (>50 rejected)
        mockMvc.perform(get("/api/v1/events/trending").param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        mockMvc.perform(get("/api/v1/events/trending").param("limit", "51"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LIMIT"));

        // 6. Swagger exposes all 4 endpoints
        MvcResult apiDocs = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();
        JsonNode paths = objectMapper.readTree(apiDocs.getResponse().getContentAsString()).get("paths");
        assertThat(paths.has("/api/v1/events/recommendations")).isTrue();
        assertThat(paths.has("/api/v1/events/{eventId}/similar")).isTrue();
        assertThat(paths.has("/api/v1/recommendations/preferences/me")).isTrue();
        assertThat(paths.has("/api/v1/events/trending")).isTrue();
    }
}
