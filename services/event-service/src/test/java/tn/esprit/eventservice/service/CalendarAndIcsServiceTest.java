package tn.esprit.eventservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.eventservice.dto.CalendarConflictRequest;
import tn.esprit.eventservice.dto.CalendarConflictResponse;
import tn.esprit.eventservice.dto.CalendarEventResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventHistory;
import tn.esprit.eventservice.enums.CalendarScope;
import tn.esprit.eventservice.enums.EventAction;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.repository.EventHistoryRepository;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.FavoriteRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CalendarAndIcsServiceTest {

    private static final ZoneId TUNIS_ZONE = ZoneId.of("Africa/Tunis");
    // Fixed instant: 2026-12-26 14:00:00 Africa/Tunis (UTC+1)
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-26T13:00:00Z"), TUNIS_ZONE);

    @Mock
    private EventRepository eventRepository;
    @Mock
    private RegistrationRepository registrationRepository;
    @Mock
    private WaitingListRepository waitingListRepository;
    @Mock
    private FavoriteRepository favoriteRepository;
    @Mock
    private EventHistoryRepository eventHistoryRepository;

    private CalendarServiceImpl calendarService;
    private IcsExportService icsExportService;

    @BeforeEach
    void setUp() {
        calendarService = new CalendarServiceImpl(
                eventRepository, registrationRepository, waitingListRepository, favoriteRepository
        );
        calendarService.setClock(FIXED_CLOCK);

        icsExportService = new IcsExportService(
                eventRepository, eventHistoryRepository, calendarService, calendarService
        );
    }

    private Event buildEvent(UUID id, String title, EventStatus status, LocalDate date, String timeRange, String city, String location, int capacity) {
        return Event.builder()
                .id(id)
                .title(title)
                .category(EventCategory.EXHIBITION)
                .status(status)
                .date(date)
                .timeRange(timeRange)
                .location(location)
                .city(city)
                .capacity(capacity)
                .imageUrl("/img.jpg")
                .description("BMW event; special chars, line1\nline2 \\ café — éàü")
                .createdAt(Instant.parse("2026-12-01T10:00:00Z"))
                .build();
    }

    @Test
    void getCalendarEventsShouldValidateRangeRequireUserIdForPersonalScopesAndComputeSpots() {
        LocalDate start = LocalDate.of(2027, 1, 1);
        assertThatThrownBy(() -> calendarService.getCalendarEvents(start, start.minusDays(1), null, null, null, CalendarScope.ALL, null))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> calendarService.getCalendarEvents(start, start.plusDays(366), null, null, null, CalendarScope.ALL, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("366");
        assertThatThrownBy(() -> calendarService.getCalendarEvents(start, start.plusDays(10), null, null, null, CalendarScope.REGISTERED, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("userId");
        assertThatThrownBy(() -> calendarService.getCalendarEvents(start, start.plusDays(10), null, null, null, CalendarScope.FAVORITES, " "))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("userId");

        UUID openId = UUID.randomUUID();
        UUID cancelledId = UUID.randomUUID();
        Event open = buildEvent(openId, "Munich Pavilion", EventStatus.REGISTRATION_OPEN, LocalDate.of(2027, 1, 10), "17:00 – 20:00", "Munich", "BMW Welt", 10);
        Event cancelled = buildEvent(cancelledId, "Cancelled Night", EventStatus.CANCELLED, LocalDate.of(2027, 1, 11), "18:00 – 21:00", "Munich", "BMW Welt", 10);

        when(eventRepository.findByDateBetweenOrderByDateAscIdAsc(start, start.plusDays(30)))
                .thenReturn(List.of(open, cancelled));
        when(registrationRepository.countConfirmedByEventIds(any()))
                .thenReturn(List.<Object[]>of(new Object[]{openId, 6L}));
        when(waitingListRepository.countActiveOffersByEventIds(any(), any()))
                .thenReturn(List.<Object[]>of(new Object[]{openId, 2L}));
        when(registrationRepository.findConfirmedEventIdsByUserIdAndEventIds(eq("usr-1"), any()))
                .thenReturn(List.of(openId));
        when(favoriteRepository.findEventIdsByUserId("usr-1")).thenReturn(List.of(cancelledId));

        List<CalendarEventResponse> all = calendarService.getCalendarEvents(
                start, start.plusDays(30), null, null, null, CalendarScope.ALL, "usr-1"
        );
        assertThat(all).hasSize(2);
        CalendarEventResponse first = all.get(0);
        assertThat(first.getRegisteredCount()).isEqualTo(6L);
        assertThat(first.getReservedCount()).isEqualTo(2L);
        assertThat(first.getAvailableSpots()).isEqualTo(2L);
        assertThat(first.isRegistered()).isTrue();
        assertThat(first.isFavorite()).isFalse();
        assertThat(first.getStartDateTime().toString()).isEqualTo("2027-01-10T17:00+01:00");

        CalendarEventResponse second = all.get(1);
        assertThat(second.getStatus()).isEqualTo(EventStatus.CANCELLED);
        assertThat(second.getAvailableSpots()).isZero();
        assertThat(second.isFavorite()).isTrue();

        List<CalendarEventResponse> favOnly = calendarService.getCalendarEvents(
                start, start.plusDays(30), null, null, null, CalendarScope.FAVORITES, "usr-1"
        );
        assertThat(favOnly).extracting(CalendarEventResponse::getId).containsExactly(cancelledId);
    }

    @Test
    void detectConflictsShouldDetectOverlapsIgnoreConsecutiveCancelledPostponedAndExcludeSelf() {
        LocalDate date = LocalDate.of(2027, 2, 14);
        UUID existingId = UUID.randomUUID();
        Event existing = buildEvent(existingId, "Morning Expo", EventStatus.REGISTRATION_OPEN, date, "10:00 – 12:00", "Munich", "BMW Welt Atrium", 50);
        Event cancelled = buildEvent(UUID.randomUUID(), "Cancelled Slot", EventStatus.CANCELLED, date, "10:30 – 13:00", "Munich", "BMW Welt Atrium", 50);
        Event postponed = buildEvent(UUID.randomUUID(), "Postponed Slot", EventStatus.POSTPONED, date, "10:30 – 13:00", "Munich", "BMW Welt Atrium", 50);

        when(eventRepository.findByDate(date)).thenReturn(List.of(existing, cancelled, postponed));

        // Overlapping with normalized case/spacing
        CalendarConflictResponse overlap = calendarService.detectConflicts(CalendarConflictRequest.builder()
                .date(date).timeRange("11:00 - 13:00").city("  munich ").location("bmw welt   atrium").build());
        assertThat(overlap.isHasConflicts()).isTrue();
        assertThat(overlap.getConflictCount()).isEqualTo(1);
        assertThat(overlap.getConflicts().get(0).getId()).isEqualTo(existingId);

        // Consecutive [12:00, 14:00] -> no conflict
        CalendarConflictResponse consecutive = calendarService.detectConflicts(CalendarConflictRequest.builder()
                .date(date).timeRange("12:00 - 14:00").city("Munich").location("BMW Welt Atrium").build());
        assertThat(consecutive.isHasConflicts()).isFalse();

        // Different venue -> no conflict
        CalendarConflictResponse otherVenue = calendarService.detectConflicts(CalendarConflictRequest.builder()
                .date(date).timeRange("11:00 - 13:00").city("Munich").location("Other Hall").build());
        assertThat(otherVenue.isHasConflicts()).isFalse();

        // Exclude self -> no conflict
        CalendarConflictResponse excluded = calendarService.detectConflicts(CalendarConflictRequest.builder()
                .date(date).timeRange("11:00 - 13:00").city("Munich").location("BMW Welt Atrium").excludeEventId(existingId).build());
        assertThat(excluded.isHasConflicts()).isFalse();
    }

    @Test
    void icsExportShouldConvertTunisToUtcEscapeFoldUtf8IncludeSequenceAndHandleStatuses() {
        UUID eventId = UUID.randomUUID();
        Event event = buildEvent(
                eventId,
                "BMW Édition Spéciale — Neue Klasse & i7 Showcase, Munich; Private Evening",
                EventStatus.REGISTRATION_OPEN,
                LocalDate.of(2027, 2, 14),
                "17:00 – 20:00",
                "Munich",
                "BMW Welt Atrium",
                100
        );
        Instant historyAt = Instant.parse("2026-12-20T15:30:00Z");
        EventHistory rescheduled = EventHistory.builder()
                .id(UUID.randomUUID())
                .event(event)
                .action(EventAction.RESCHEDULED)
                .performedAt(historyAt)
                .build();

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(eventHistoryRepository.findByEventIdOrderByPerformedAtDescIdAsc(eventId)).thenReturn(List.of(rescheduled));

        IcsExportService.IcsDocument doc = icsExportService.exportEvent(eventId);
        String ics = new String(doc.content(), StandardCharsets.UTF_8);

        assertThat(ics).contains("\r\n");
        // Africa/Tunis (UTC+1): 17:00 – 20:00 local == 16:00 – 19:00 UTC
        assertThat(ics).contains("DTSTART:20270214T160000Z");
        assertThat(ics).contains("DTEND:20270214T190000Z");
        assertThat(ics).contains("UID:event-" + eventId + "@bmw-drivehub");
        assertThat(ics).contains("STATUS:CONFIRMED");
        assertThat(ics).contains("SEQUENCE:1");
        assertThat(ics).contains("LAST-MODIFIED:20261220T153000Z");
        // RFC 5545 escaped characters
        String unfolded = ics.replace("\r\n ", "");
        assertThat(unfolded).contains("\\;");
        assertThat(unfolded).contains("\\,");
        assertThat(unfolded).contains("\\n");
        assertThat(unfolded).contains("\\\\");
        assertThat(unfolded).contains("café");

        // Every folded line must be <= 75 UTF-8 octets
        for (String line : ics.split("\r\n")) {
            if (!line.isEmpty()) {
                assertThat(line.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(75);
            }
        }

        // CANCELLED exports with STATUS:CANCELLED
        event.setStatus(EventStatus.CANCELLED);
        String cancelledIcs = new String(icsExportService.exportEvent(eventId).content(), StandardCharsets.UTF_8);
        assertThat(cancelledIcs).contains("STATUS:CANCELLED");

        // POSTPONED rejected for single export
        event.setStatus(EventStatus.POSTPONED);
        assertThatThrownBy(() -> icsExportService.exportEvent(eventId))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("postponed");
    }
}
