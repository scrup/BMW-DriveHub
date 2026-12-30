package tn.esprit.eventservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionTemplate;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.WaitingListEntryResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.WaitingListEntry;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.enums.WaitingListStatus;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.mapper.EventMapper;
import tn.esprit.eventservice.mapper.WaitingListMapper;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WaitingListServiceImplTest {

    private static final ZoneId TUNIS_ZONE = ZoneId.of("Africa/Tunis");
    // Fixed instant: 2026-12-25 14:00:00 Africa/Tunis (UTC+1)
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-25T13:00:00Z"), TUNIS_ZONE);

    @Mock
    private EventRepository eventRepository;

    @Mock
    private RegistrationRepository registrationRepository;

    @Mock
    private WaitingListRepository waitingListRepository;

    @Mock
    private ITicketService ticketService;

    @Mock
    private TransactionTemplate transactionTemplate;

    private WaitingListAllocator allocator;
    private WaitingListServiceImpl waitingListService;

    @BeforeEach
    void setUp() {
        allocator = new WaitingListAllocator(
                eventRepository, registrationRepository, waitingListRepository, transactionTemplate, event -> {}
        );
        allocator.setClock(FIXED_CLOCK);
        allocator.setOfferDurationHours(24L);

        waitingListService = new WaitingListServiceImpl(
                eventRepository,
                registrationRepository,
                waitingListRepository,
                ticketService,
                allocator,
                new EventMapper(),
                new WaitingListMapper()
        );
    }

    private Event buildEvent(UUID id, LocalDate date, String timeRange, int capacity, EventStatus status) {
        return Event.builder()
                .id(id)
                .title("BMW Track Day")
                .category(EventCategory.TRACK_EXPERIENCE)
                .status(status)
                .date(date)
                .timeRange(timeRange)
                .location("Circuit")
                .city("Tunis")
                .capacity(capacity)
                .featuredModels(List.of("BMW M3"))
                .imageUrl("/img.jpg")
                .description("Circuit track experience event.")
                .build();
    }

    @Test
    void expireAndAllocateShouldRespectFifoAndCapExpiryAtEventStart() {
        UUID eventId = UUID.randomUUID();
        // Event starts in 6 hours (20:00 Tunis today), so 24h offer must be capped at 20:00 Tunis.
        Event event = buildEvent(eventId, LocalDate.of(2026, 12, 25), "20:00 – 22:00", 5, EventStatus.FULL);
        ZonedDateTime now = ZonedDateTime.now(FIXED_CLOCK);
        Instant eventStart = ZonedDateTime.of(2026, 12, 25, 20, 0, 0, 0, TUNIS_ZONE).toInstant();

        WaitingListEntry first = WaitingListEntry.builder()
                .id(UUID.randomUUID())
                .event(event)
                .userId("usr-first")
                .joinedAt(now.toInstant().minus(Duration.ofHours(2)))
                .status(WaitingListStatus.WAITING)
                .build();
        WaitingListEntry second = WaitingListEntry.builder()
                .id(UUID.randomUUID())
                .event(event)
                .userId("usr-second")
                .joinedAt(now.toInstant().minus(Duration.ofHours(1)))
                .status(WaitingListStatus.WAITING)
                .build();

        when(waitingListRepository.findExpiredOffersByEventId(eventId, now.toInstant())).thenReturn(List.of());
        when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED)).thenReturn(4L);
        when(waitingListRepository.countByEventIdAndStatusAndExpiresAtAfter(eventId, WaitingListStatus.OFFERED, now.toInstant()))
                .thenReturn(0L);
        when(waitingListRepository.findByEventIdAndStatusOrderByJoinedAtAscIdAsc(eventId, WaitingListStatus.WAITING))
                .thenReturn(List.of(first, second));
        when(waitingListRepository.saveAndFlush(any(WaitingListEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        WaitingListAllocator.AllocationResult result = allocator.expireAndAllocate(event, now);

        assertThat(result.offeredCount()).isEqualTo(1);
        assertThat(first.getStatus()).isEqualTo(WaitingListStatus.OFFERED);
        assertThat(first.getExpiresAt()).isEqualTo(eventStart);
        assertThat(second.getStatus()).isEqualTo(WaitingListStatus.WAITING);
        assertThat(event.getStatus()).isEqualTo(EventStatus.FULL);
    }

    @Test
    void joinShouldRejectNotFullAlreadyRegisteredDuplicatesAndStartedEvents() {
        UUID eventId = UUID.randomUUID();
        Event openEvent = buildEvent(eventId, LocalDate.of(2026, 12, 30), "10:00 – 14:00", 10, EventStatus.REGISTRATION_OPEN);

        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(openEvent));
        when(waitingListRepository.findExpiredOffersByEventId(eq(eventId), any())).thenReturn(List.of());
        when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED)).thenReturn(5L);
        when(waitingListRepository.countByEventIdAndStatusAndExpiresAtAfter(eq(eventId), eq(WaitingListStatus.OFFERED), any()))
                .thenReturn(0L);
        when(registrationRepository.findByEventIdAndUserId(eventId, "usr-new")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> waitingListService.joinWaitingList(eventId, "usr-new"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("register directly");

        // Already registered
        Event fullEvent = buildEvent(eventId, LocalDate.of(2026, 12, 30), "10:00 – 14:00", 5, EventStatus.FULL);
        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(fullEvent));
        when(registrationRepository.findByEventIdAndUserId(eventId, "usr-reg"))
                .thenReturn(Optional.of(Registration.builder().status(RegistrationStatus.CONFIRMED).build()));
        assertThatThrownBy(() -> waitingListService.joinWaitingList(eventId, "usr-reg"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already registered");

        // Duplicate waiting
        when(registrationRepository.findByEventIdAndUserId(eventId, "usr-dup")).thenReturn(Optional.empty());
        when(waitingListRepository.findByEventIdAndUserId(eventId, "usr-dup"))
                .thenReturn(Optional.of(WaitingListEntry.builder().status(WaitingListStatus.WAITING).build()));
        assertThatThrownBy(() -> waitingListService.joinWaitingList(eventId, "usr-dup"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already on the waiting list");

        // Started event
        Event started = buildEvent(eventId, LocalDate.of(2026, 12, 25), "13:00 – 16:00", 5, EventStatus.FULL);
        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(started));
        assertThatThrownBy(() -> waitingListService.joinWaitingList(eventId, "usr-new"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("started");
    }

    @Test
    void acceptOfferShouldConfirmRegistrationIssueTicketAndRejectExpiredOffer() {
        UUID eventId = UUID.randomUUID();
        Event fullEvent = buildEvent(eventId, LocalDate.of(2026, 12, 30), "10:00 – 14:00", 5, EventStatus.FULL);
        Instant nowInstant = Instant.now(FIXED_CLOCK);

        WaitingListEntry activeOffer = WaitingListEntry.builder()
                .id(UUID.randomUUID())
                .event(fullEvent)
                .userId("usr-offer")
                .status(WaitingListStatus.OFFERED)
                .offeredAt(nowInstant.minus(Duration.ofHours(1)))
                .expiresAt(nowInstant.plus(Duration.ofHours(23)))
                .build();

        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(fullEvent));
        when(waitingListRepository.findByEventIdAndUserId(eventId, "usr-offer")).thenReturn(Optional.of(activeOffer));
        when(registrationRepository.findByEventIdAndUserId(eventId, "usr-offer")).thenReturn(Optional.empty());
        when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED)).thenReturn(4L, 5L);
        when(registrationRepository.saveAndFlush(any(Registration.class))).thenAnswer(inv -> {
            Registration r = inv.getArgument(0);
            r.setId(UUID.randomUUID());
            return r;
        });
        when(waitingListRepository.saveAndFlush(any(WaitingListEntry.class))).thenAnswer(inv -> inv.getArgument(0));
        when(waitingListRepository.countByEventIdAndStatusAndExpiresAtAfter(eventId, WaitingListStatus.OFFERED, nowInstant))
                .thenReturn(0L);

        EventResponse response = waitingListService.acceptOffer(eventId, "usr-offer");

        assertThat(activeOffer.getStatus()).isEqualTo(WaitingListStatus.CONFIRMED);
        assertThat(response.getRegisteredCount()).isEqualTo(5L);
        assertThat(response.getRegisteredUserIds()).containsExactly("usr-offer");
        verify(ticketService).issueOrRenewTicket(any(Registration.class), eq(nowInstant));

        // Expired offer rejected
        activeOffer.setStatus(WaitingListStatus.OFFERED);
        activeOffer.setExpiresAt(nowInstant.minusSeconds(10));
        assertThatThrownBy(() -> waitingListService.acceptOffer(eventId, "usr-offer"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void rejoinAfterCancelledShouldResetJoinedAtToEndOfQueue() {
        UUID eventId = UUID.randomUUID();
        Event fullEvent = buildEvent(eventId, LocalDate.of(2026, 12, 30), "10:00 – 14:00", 5, EventStatus.FULL);
        Instant oldJoinedAt = Instant.parse("2026-12-01T10:00:00Z");
        WaitingListEntry cancelled = WaitingListEntry.builder()
                .id(UUID.randomUUID())
                .event(fullEvent)
                .userId("usr-rejoin")
                .joinedAt(oldJoinedAt)
                .status(WaitingListStatus.CANCELLED)
                .build();

        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(fullEvent));
        when(waitingListRepository.findExpiredOffersByEventId(eq(eventId), any())).thenReturn(List.of());
        when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED)).thenReturn(5L);
        when(waitingListRepository.countByEventIdAndStatusAndExpiresAtAfter(eq(eventId), eq(WaitingListStatus.OFFERED), any()))
                .thenReturn(0L);
        when(registrationRepository.findByEventIdAndUserId(eventId, "usr-rejoin")).thenReturn(Optional.empty());
        when(waitingListRepository.findByEventIdAndUserId(eventId, "usr-rejoin")).thenReturn(Optional.of(cancelled));
        when(waitingListRepository.saveAndFlush(cancelled)).thenReturn(cancelled);
        when(waitingListRepository.countWaitingAhead(eq(eventId), any(), eq(cancelled.getId()))).thenReturn(2L);

        WaitingListEntryResponse response = waitingListService.joinWaitingList(eventId, "usr-rejoin");

        assertThat(cancelled.getStatus()).isEqualTo(WaitingListStatus.WAITING);
        assertThat(cancelled.getJoinedAt()).isEqualTo(Instant.now(FIXED_CLOCK));
        assertThat(cancelled.getJoinedAt()).isAfter(oldJoinedAt);
        assertThat(response.getPosition()).isEqualTo(3L);
    }
}
