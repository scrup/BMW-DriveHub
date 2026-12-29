package tn.esprit.eventservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import tn.esprit.eventservice.dto.EventSessionRequest;
import tn.esprit.eventservice.dto.EventSessionResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventSession;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.SessionBooking;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.enums.SessionBookingStatus;
import tn.esprit.eventservice.enums.SessionStatus;
import tn.esprit.eventservice.enums.SessionType;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.mapper.EventSessionMapper;
import tn.esprit.eventservice.mapper.SessionBookingMapper;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.EventSessionRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.SessionBookingRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventSessionServiceImplTest {

    private static final ZoneId TUNIS_ZONE = ZoneId.of("Africa/Tunis");
    // 2026-12-26 11:00:00 Africa/Tunis
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-26T10:00:00Z"), TUNIS_ZONE);

    @Mock
    private EventRepository eventRepository;
    @Mock
    private EventSessionRepository eventSessionRepository;
    @Mock
    private RegistrationRepository registrationRepository;
    @Mock
    private SessionBookingRepository sessionBookingRepository;

    private EventSessionServiceImpl sessionService;

    @BeforeEach
    void setUp() {
        TransactionTemplate directTxTemplate = new TransactionTemplate() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(null);
            }
        };
        sessionService = new EventSessionServiceImpl(
                eventRepository,
                eventSessionRepository,
                registrationRepository,
                sessionBookingRepository,
                new EventSessionMapper(),
                new SessionBookingMapper(),
                directTxTemplate,
                event -> {}
        );
        sessionService.setClock(FIXED_CLOCK);
    }

    private Event futureEvent(UUID id, int capacity) {
        return Event.builder()
                .id(id)
                .title("BMW M Track Experience")
                .category(EventCategory.TRACK_EXPERIENCE)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.of(2027, 6, 15))
                .timeRange("09:00 – 18:00")
                .location("Circuit du Belvédère")
                .city("Tunis")
                .capacity(capacity)
                .imageUrl("https://example.com/event.jpg")
                .description("Full-day BMW driving program.")
                .build();
    }

    private EventSessionRequest sessionRequest(LocalTime start, LocalTime end, String location, int capacity, boolean bookingRequired) {
        return EventSessionRequest.builder()
                .title("M3 Track Briefing")
                .description("Safety and racing line briefing.")
                .type(SessionType.WORKSHOP)
                .startTime(start)
                .endTime(end)
                .location(location)
                .speaker("Marc Weber")
                .capacity(capacity)
                .bookingRequired(bookingRequired)
                .build();
    }

    @Test
    void createSessionRejectsOutsideEventHoursAndVenueOverlap() {
        UUID eventId = UUID.randomUUID();
        Event event = futureEvent(eventId, 20);
        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(event));

        EventSessionRequest outsideHours = sessionRequest(LocalTime.of(8, 0), LocalTime.of(10, 0), "Pit Lane", 10, true);
        assertThatThrownBy(() -> sessionService.createSession(eventId, outsideHours))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("must fall within the event hours");

        EventSession existing = EventSession.builder()
                .id(UUID.randomUUID())
                .event(event)
                .title("Morning Drive")
                .description("Track session")
                .type(SessionType.TEST_DRIVE)
                .startTime(LocalTime.of(10, 0))
                .endTime(LocalTime.of(11, 30))
                .location("Pit Lane A")
                .capacity(10)
                .bookingRequired(true)
                .status(SessionStatus.SCHEDULED)
                .build();
        when(eventSessionRepository.findByEventIdForUpdate(eventId)).thenReturn(List.of(existing));

        EventSessionRequest overlappingSameVenue = sessionRequest(
                LocalTime.of(11, 0), LocalTime.of(12, 0), "  pit   lane a ", 8, true
        );
        assertThatThrownBy(() -> sessionService.createSession(eventId, overlappingSameVenue))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already scheduled");

        // Consecutive in same venue or simultaneous in different venue should succeed
        when(eventSessionRepository.saveAndFlush(any(EventSession.class)))
                .thenAnswer(invocation -> {
                    EventSession s = invocation.getArgument(0);
                    s.setId(UUID.randomUUID());
                    return s;
                });

        EventSessionResponse consecutive = sessionService.createSession(
                eventId,
                sessionRequest(LocalTime.of(11, 30), LocalTime.of(12, 30), "Pit Lane A", 8, true)
        );
        assertThat(consecutive.getStatus()).isEqualTo(SessionStatus.SCHEDULED);
        assertThat(consecutive.getAvailableSpots()).isEqualTo(8L);
    }

    @Test
    void bookSessionEnforcesRegistrationBookingRequiredAndNoOverlap() {
        UUID eventId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        Event event = futureEvent(eventId, 20);
        EventSession freeSession = EventSession.builder()
                .id(sessionId)
                .event(event)
                .title("Open Networking")
                .description("Open to all attendees.")
                .type(SessionType.NETWORKING)
                .startTime(LocalTime.of(12, 0))
                .endTime(LocalTime.of(13, 0))
                .location("Lounge")
                .capacity(20)
                .bookingRequired(false)
                .status(SessionStatus.SCHEDULED)
                .build();

        when(eventSessionRepository.findEventIdById(sessionId)).thenReturn(Optional.of(eventId));
        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(event));
        when(eventSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(freeSession));

        assertThatThrownBy(() -> sessionService.bookSession(sessionId, "user-1"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("does not require a booking");

        freeSession.setBookingRequired(true);
        when(registrationRepository.findByEventIdAndUserId(eventId, "user-1")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> sessionService.bookSession(sessionId, "user-1"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("confirmed registration");

        Registration reg = Registration.builder()
                .id(UUID.randomUUID())
                .event(event)
                .userId("user-1")
                .status(RegistrationStatus.CONFIRMED)
                .build();
        when(registrationRepository.findByEventIdAndUserId(eventId, "user-1")).thenReturn(Optional.of(reg));
        when(sessionBookingRepository.findBySessionIdAndRegistrationId(sessionId, reg.getId()))
                .thenReturn(Optional.empty());
        when(sessionBookingRepository.countBySessionIdAndStatus(sessionId, SessionBookingStatus.CONFIRMED))
                .thenReturn(0L);

        EventSession otherSession = EventSession.builder()
                .id(UUID.randomUUID())
                .event(event)
                .title("M4 Demo")
                .startTime(LocalTime.of(12, 30))
                .endTime(LocalTime.of(13, 30))
                .status(SessionStatus.SCHEDULED)
                .build();
        SessionBooking existingBooking = SessionBooking.builder()
                .id(UUID.randomUUID())
                .session(otherSession)
                .registration(reg)
                .status(SessionBookingStatus.CONFIRMED)
                .build();
        when(sessionBookingRepository.findByRegistrationIdAndStatus(reg.getId(), SessionBookingStatus.CONFIRMED))
                .thenReturn(List.of(existingBooking));

        assertThatThrownBy(() -> sessionService.bookSession(sessionId, "user-1"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("overlaps with another session");
    }

    @Test
    void effectiveStatusBecomesCompletedAfterSessionEndTimeInTunis() {
        UUID eventId = UUID.randomUUID();
        Event todayEvent = Event.builder()
                .id(eventId)
                .title("Today Event")
                .category(EventCategory.EXHIBITION)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.of(2026, 12, 26))
                .timeRange("09:00 – 17:00")
                .location("Showroom")
                .city("Tunis")
                .capacity(20)
                .imageUrl("https://example.com/a.jpg")
                .description("Today conference")
                .build();

        EventSession endedSession = EventSession.builder()
                .id(UUID.randomUUID())
                .event(todayEvent)
                .title("Morning Keynote")
                .description("Finished at 10:30")
                .type(SessionType.PRESENTATION)
                .startTime(LocalTime.of(9, 30))
                .endTime(LocalTime.of(10, 30))
                .location("Hall A")
                .capacity(20)
                .bookingRequired(true)
                .status(SessionStatus.SCHEDULED)
                .build();

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(todayEvent));
        when(eventSessionRepository.findByEventIdOrderByStartTimeAscIdAsc(eventId))
                .thenReturn(List.of(endedSession));
        when(sessionBookingRepository.countBySessionIdsAndStatus(List.of(endedSession.getId()), SessionBookingStatus.CONFIRMED))
                .thenReturn(List.of());

        List<EventSessionResponse> responses = sessionService.getEventSessions(eventId, null);
        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getStatus()).isEqualTo(SessionStatus.COMPLETED);
    }
}
