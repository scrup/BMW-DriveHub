package tn.esprit.eventservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionTemplate;
import tn.esprit.eventservice.dto.EventImpactResponse;
import tn.esprit.eventservice.dto.EventLifecycleRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.RescheduleEventRequest;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventHistory;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.WaitingListEntry;
import tn.esprit.eventservice.enums.EventAction;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.enums.WaitingListStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.mapper.EventHistoryMapper;
import tn.esprit.eventservice.mapper.EventMapper;
import tn.esprit.eventservice.repository.EventHistoryRepository;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.EventSessionRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.SessionBookingRepository;
import tn.esprit.eventservice.repository.TicketRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventLifecycleServiceImplTest {

    private static final ZoneId TUNIS_ZONE = ZoneId.of("Africa/Tunis");
    // 2026-12-26 14:00:00 Africa/Tunis
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-26T13:00:00Z"), TUNIS_ZONE);

    @Mock
    private EventRepository eventRepository;
    @Mock
    private RegistrationRepository registrationRepository;
    @Mock
    private TicketRepository ticketRepository;
    @Mock
    private WaitingListRepository waitingListRepository;
    @Mock
    private EventHistoryRepository eventHistoryRepository;
    @Mock
    private EventSessionRepository eventSessionRepository;
    @Mock
    private SessionBookingRepository sessionBookingRepository;
    @Mock
    private TransactionTemplate transactionTemplate;

    private WaitingListAllocator allocator;
    private EventLifecycleServiceImpl lifecycleService;

    @BeforeEach
    void setUp() {
        allocator = new WaitingListAllocator(
                eventRepository, registrationRepository, waitingListRepository, transactionTemplate, event -> {}
        );
        allocator.setClock(FIXED_CLOCK);

        lifecycleService = new EventLifecycleServiceImpl(
                eventRepository,
                registrationRepository,
                ticketRepository,
                waitingListRepository,
                eventHistoryRepository,
                eventSessionRepository,
                sessionBookingRepository,
                allocator,
                new EventMapper(),
                new EventHistoryMapper(),
                event -> {}
        );
    }

    private Event buildEvent(UUID id, EventStatus status, LocalDate date, String timeRange, int capacity) {
        return Event.builder()
                .id(id)
                .title("BMW M Track Experience")
                .category(EventCategory.TRACK_EXPERIENCE)
                .status(status)
                .date(date)
                .timeRange(timeRange)
                .location("Circuit")
                .city("Tunis")
                .capacity(capacity)
                .featuredModels(List.of("BMW M4"))
                .imageUrl("/img.jpg")
                .description("Guided circuit experience.")
                .build();
    }

    @Test
    void cancelEventShouldCancelRegistrationsAndWaitingListAndLogHistory() {
        UUID id = UUID.randomUUID();
        Event event = buildEvent(id, EventStatus.FULL, LocalDate.of(2026, 12, 30), "09:00 – 17:00", 5);
        Registration confirmed = Registration.builder().id(UUID.randomUUID()).event(event).userId("u1").status(RegistrationStatus.CONFIRMED).build();
        WaitingListEntry waiting = WaitingListEntry.builder().id(UUID.randomUUID()).event(event).userId("u2").status(WaitingListStatus.WAITING).build();
        WaitingListEntry offered = WaitingListEntry.builder().id(UUID.randomUUID()).event(event).userId("u3").status(WaitingListStatus.OFFERED).offeredAt(Instant.now(FIXED_CLOCK)).expiresAt(Instant.now(FIXED_CLOCK).plusSeconds(3600)).build();

        when(eventRepository.findByIdForUpdate(id)).thenReturn(Optional.of(event));
        when(eventRepository.saveAndFlush(event)).thenReturn(event);
        when(registrationRepository.findByEventIdAndStatus(id, RegistrationStatus.CONFIRMED)).thenReturn(List.of(confirmed));
        when(waitingListRepository.findByEventIdAndStatusOrderByJoinedAtAscIdAsc(id, WaitingListStatus.WAITING)).thenReturn(List.of(waiting));
        when(waitingListRepository.findByEventIdAndStatusOrderByJoinedAtAscIdAsc(id, WaitingListStatus.OFFERED)).thenReturn(List.of(offered));

        EventResponse response = lifecycleService.cancelEvent(id, new EventLifecycleRequest("Severe weather alert", "admin-1"));

        assertThat(response.getStatus()).isEqualTo(EventStatus.CANCELLED);
        assertThat(response.getCancellationReason()).isEqualTo("Severe weather alert");
        assertThat(confirmed.getStatus()).isEqualTo(RegistrationStatus.CANCELLED);
        assertThat(waiting.getStatus()).isEqualTo(WaitingListStatus.CANCELLED);
        assertThat(offered.getStatus()).isEqualTo(WaitingListStatus.CANCELLED);
        assertThat(offered.getExpiresAt()).isNull();

        ArgumentCaptor<EventHistory> historyCaptor = ArgumentCaptor.forClass(EventHistory.class);
        verify(eventHistoryRepository).saveAndFlush(historyCaptor.capture());
        EventHistory history = historyCaptor.getValue();
        assertThat(history.getAction()).isEqualTo(EventAction.CANCELLED);
        assertThat(history.getPreviousStatus()).isEqualTo(EventStatus.FULL);
        assertThat(history.getNewStatus()).isEqualTo(EventStatus.CANCELLED);
        assertThat(history.getPerformedBy()).isEqualTo("admin-1");
        verify(registrationRepository, never()).delete(any());
    }

    @Test
    void cancelAndPostponeShouldRejectStartedCompletedAndBlankReason() {
        UUID id = UUID.randomUUID();
        Event started = buildEvent(id, EventStatus.REGISTRATION_OPEN, LocalDate.of(2026, 12, 26), "12:00 – 18:00", 10);
        when(eventRepository.findByIdForUpdate(id)).thenReturn(Optional.of(started));

        assertThatThrownBy(() -> lifecycleService.cancelEvent(id, new EventLifecycleRequest("Valid reason", "admin-1")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("started");
        assertThatThrownBy(() -> lifecycleService.postponeEvent(id, new EventLifecycleRequest("Valid reason", "admin-1")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("started");
        assertThatThrownBy(() -> lifecycleService.cancelEvent(id, new EventLifecycleRequest("  ", "admin-1")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void postponeShouldReturnOfferedEntriesToWaitingPreservingFifoAndAllocatorShouldSkipPostponed() {
        UUID id = UUID.randomUUID();
        Event event = buildEvent(id, EventStatus.FULL, LocalDate.of(2026, 12, 30), "09:00 – 17:00", 5);
        Instant originalJoinedAt = Instant.parse("2026-12-20T08:00:00Z");
        WaitingListEntry offered = WaitingListEntry.builder()
                .id(UUID.randomUUID())
                .event(event)
                .userId("u-offer")
                .joinedAt(originalJoinedAt)
                .status(WaitingListStatus.OFFERED)
                .offeredAt(Instant.now(FIXED_CLOCK))
                .expiresAt(Instant.now(FIXED_CLOCK).plusSeconds(3600))
                .build();

        when(eventRepository.findByIdForUpdate(id)).thenReturn(Optional.of(event));
        when(eventRepository.saveAndFlush(event)).thenReturn(event);
        when(waitingListRepository.findByEventIdAndStatusOrderByJoinedAtAscIdAsc(id, WaitingListStatus.OFFERED)).thenReturn(List.of(offered));
        when(registrationRepository.countByEventIdAndStatus(id, RegistrationStatus.CONFIRMED)).thenReturn(4L);

        EventResponse response = lifecycleService.postponeEvent(id, new EventLifecycleRequest("Venue maintenance", "admin-1"));

        assertThat(response.getStatus()).isEqualTo(EventStatus.POSTPONED);
        assertThat(response.getRegisteredCount()).isEqualTo(4L);
        assertThat(offered.getStatus()).isEqualTo(WaitingListStatus.WAITING);
        assertThat(offered.getJoinedAt()).isEqualTo(originalJoinedAt);
        assertThat(offered.getOfferedAt()).isNull();
        assertThat(offered.getExpiresAt()).isNull();

        // Scheduler/allocator must NOT offer spots while event is POSTPONED
        WaitingListAllocator.AllocationResult alloc = allocator.expireAndAllocate(event, allocator.currentDateTime());
        assertThat(alloc.offeredCount()).isZero();
        verify(waitingListRepository, never()).findByEventIdAndStatusOrderByJoinedAtAscIdAsc(id, WaitingListStatus.WAITING);
    }

    @Test
    void rescheduleShouldValidateStateAndRestoreStatusAndRecordOldAndNewDates() {
        UUID id = UUID.randomUUID();
        Event cancelled = buildEvent(id, EventStatus.CANCELLED, LocalDate.of(2026, 12, 30), "09:00 – 17:00", 5);
        when(eventRepository.findByIdForUpdate(id)).thenReturn(Optional.of(cancelled));

        RescheduleEventRequest req = RescheduleEventRequest.builder()
                .newDate(LocalDate.of(2027, 1, 20))
                .newTimeRange("10:00 - 16:00")
                .reason("Confirmed new venue date")
                .performedBy("admin-1")
                .targetStatus(EventStatus.REGISTRATION_OPEN)
                .build();

        assertThatThrownBy(() -> lifecycleService.rescheduleEvent(id, req))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("cancelled");

        Event postponed = buildEvent(id, EventStatus.POSTPONED, LocalDate.of(2026, 12, 30), "09:00 – 17:00", 5);
        when(eventRepository.findByIdForUpdate(id)).thenReturn(Optional.of(postponed));
        when(eventRepository.saveAndFlush(postponed)).thenReturn(postponed);
        when(registrationRepository.countByEventIdAndStatus(id, RegistrationStatus.CONFIRMED)).thenReturn(5L);

        EventResponse response = lifecycleService.rescheduleEvent(id, req);
        assertThat(response.getStatus()).isEqualTo(EventStatus.FULL);
        assertThat(response.getDate()).isEqualTo(LocalDate.of(2027, 1, 20));
        assertThat(response.getTimeRange()).isEqualTo("10:00 – 16:00");

        ArgumentCaptor<EventHistory> historyCaptor = ArgumentCaptor.forClass(EventHistory.class);
        verify(eventHistoryRepository).saveAndFlush(historyCaptor.capture());
        EventHistory h = historyCaptor.getValue();
        assertThat(h.getAction()).isEqualTo(EventAction.RESCHEDULED);
        assertThat(h.getPreviousDate()).isEqualTo(LocalDate.of(2026, 12, 30));
        assertThat(h.getNewDate()).isEqualTo(LocalDate.of(2027, 1, 20));
        assertThat(h.getPreviousTimeRange()).isEqualTo("09:00 – 17:00");
        assertThat(h.getNewTimeRange()).isEqualTo("10:00 – 16:00");
    }

    @Test
    void getEventImpactShouldReturnCountsForRegistrationsTicketsAndWaitingList() {
        UUID id = UUID.randomUUID();
        Event event = buildEvent(id, EventStatus.FULL, LocalDate.of(2026, 12, 30), "09:00 – 17:00", 10);
        when(eventRepository.findById(id)).thenReturn(Optional.of(event));
        when(registrationRepository.countByEventIdAndStatus(id, RegistrationStatus.CONFIRMED)).thenReturn(9L);
        when(ticketRepository.countByRegistrationEventIdAndRegistrationStatusAndUsedFalse(id, RegistrationStatus.CONFIRMED)).thenReturn(7L);
        when(ticketRepository.countByRegistrationEventIdAndUsedTrue(id)).thenReturn(2L);
        when(waitingListRepository.countByEventIdAndStatus(id, WaitingListStatus.WAITING)).thenReturn(4L);
        when(waitingListRepository.countByEventIdAndStatus(id, WaitingListStatus.OFFERED)).thenReturn(1L);

        EventImpactResponse impact = lifecycleService.getEventImpact(id);
        assertThat(impact.getConfirmedRegistrations()).isEqualTo(9L);
        assertThat(impact.getActiveTickets()).isEqualTo(7L);
        assertThat(impact.getUsedTickets()).isEqualTo(2L);
        assertThat(impact.getWaitingEntries()).isEqualTo(4L);
        assertThat(impact.getOfferedEntries()).isEqualTo(1L);
    }
}
